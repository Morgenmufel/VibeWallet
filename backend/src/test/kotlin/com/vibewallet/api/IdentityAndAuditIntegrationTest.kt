package com.vibewallet.api

import com.vibewallet.PostgresTestContainer
import com.vibewallet.api.internal.IntegrationActionAuthorization
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(IdentityAndAuditIntegrationTest.TestIntegrationControllerConfiguration::class)
class IdentityAndAuditIntegrationTest {
    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val jsonMapper: JsonMapper = JsonMapper.builder().build()
    private val httpClient: HttpClient =
        HttpClient
            .newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build()

    @Test
    fun `login creates session with hashed token and returns session contract`() {
        val principalId = createPrincipal("admin", listOf("ADMIN"))
        val login = loginFor(principalId)

        val response = postJson("/api/v1/sessions", """{"login":"$login","password":"password"}""")

        assertThat(response.statusCode()).isEqualTo(200)
        val body = jsonMapper.readTree(response.body())
        val token = body.get("sessionToken").asString()
        assertThat(token).isNotBlank()
        assertThat(body.get("principalId").asString()).isEqualTo(principalId.toString())
        assertThat(body.get("roles").size()).isEqualTo(1)
        assertThat(body.get("roles").get(0).asString()).isEqualTo("ADMIN")
        assertThat(OffsetDateTime.parse(body.get("expiresAt").asString())).isAfter(OffsetDateTime.now(ZoneOffset.UTC))
        assertThat(response.headers().firstValue("X-Request-Id")).isPresent
        assertThat(response.headers().firstValue("X-Request-Id").get()).isNotBlank()

        val digest = latestSessionDigest(principalId)
        assertThat(digest).containsExactly(*sha256(token))
        assertThat(digest).isNotEqualTo(token.toByteArray())

        val auditCount =
            jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM audit.audit_event
                WHERE actor_id = ? AND action = 'session.created' AND request_id = ?
                """.trimIndent(),
                Int::class.java,
                principalId,
                response.headers().firstValue("X-Request-Id").get(),
            )
        assertThat(auditCount).isEqualTo(1)
    }

    @Test
    fun `login rejects wrong password and unknown login with uniform error`() {
        val principalId = createPrincipal("admin", listOf("ADMIN"))
        val login = loginFor(principalId)

        val wrongPassword = postJson("/api/v1/sessions", """{"login":"$login","password":"wrong"}""")
        assertErrorResponse(wrongPassword, 401, "INVALID_CREDENTIALS")
        assertThat(sessionCount(principalId)).isZero()

        val unknownLogin =
            postJson("/api/v1/sessions", """{"login":"missing-${UUID.randomUUID()}","password":"password"}""")
        assertErrorResponse(unknownLogin, 401, "INVALID_CREDENTIALS")
        assertThat(
            errorBody(unknownLogin).get("message").asString(),
        ).isEqualTo(errorBody(wrongPassword).get("message").asString())
    }

    @Test
    fun `login rejects disabled principal with invalid credentials`() {
        val principalId = createPrincipal("admin", listOf("ADMIN"), enabled = false)
        val login = loginFor(principalId)

        val response = postJson("/api/v1/sessions", """{"login":"$login","password":"password"}""")

        assertErrorResponse(response, 401, "INVALID_CREDENTIALS")
        assertThat(sessionCount(principalId)).isZero()
    }

    @Test
    fun `login validates request fields with field errors`() {
        val response = postJson("/api/v1/sessions", """{"login":"","password":""}""")

        assertErrorResponse(response, 400, "INVALID_REQUEST")
        val fieldErrors = errorBody(response).get("fieldErrors")
        assertThat(fieldErrors.has("login")).isTrue()
        assertThat(fieldErrors.has("password")).isTrue()
    }

    @Test
    fun `login rejects malformed json with uniform error`() {
        val response = postJson("/api/v1/sessions", "{not-json")

        assertErrorResponse(response, 400, "INVALID_REQUEST")
    }

    @Test
    fun `logout revokes current session and returns no content`() {
        val principalId = createPrincipal("admin", listOf("ADMIN"))
        val loginResponse = login(principalId)
        val token = jsonMapper.readTree(loginResponse.body()).get("sessionToken").asString()

        val logoutResponse = request("DELETE", "/api/v1/sessions/current", token = token)

        assertThat(logoutResponse.statusCode()).isEqualTo(204)
        assertThat(logoutResponse.body()).isEmpty()
        assertThat(latestSessionRevokedAt(principalId)).isNotNull()
        assertErrorResponse(request("GET", "/api/v1/admin/audit-events", token = token), 401, "AUTHENTICATION_REQUIRED")
        assertErrorResponse(
            request("DELETE", "/api/v1/sessions/current", token = token),
            401,
            "AUTHENTICATION_REQUIRED",
        )
        val auditCount =
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_event WHERE actor_id = ? AND action = 'session.revoked'",
                Int::class.java,
                principalId,
            )
        assertThat(auditCount).isEqualTo(1)
    }

    @Test
    fun `missing malformed and expired tokens are rejected`() {
        assertErrorResponse(request("GET", "/api/v1/admin/audit-events"), 401, "AUTHENTICATION_REQUIRED")
        assertErrorResponse(
            request("GET", "/api/v1/admin/audit-events", token = "not-a-token"),
            401,
            "AUTHENTICATION_REQUIRED",
        )

        val principalId = createPrincipal("admin", listOf("ADMIN"))
        val rawToken = newRawToken()
        jdbcTemplate.update(
            """
            INSERT INTO identity.login_session (token_digest, principal_id, created_at, expires_at)
            VALUES (?, ?, ?, ?)
            """.trimIndent(),
            sha256(rawToken),
            principalId,
            Timestamp.from(Instant.now().minusSeconds(7200)),
            Timestamp.from(Instant.now().minusSeconds(60)),
        )

        assertErrorResponse(
            request("GET", "/api/v1/admin/audit-events", token = rawToken),
            401,
            "AUTHENTICATION_REQUIRED",
        )
    }

    @Test
    fun `all six roles are enforced on admin audit endpoint`() {
        val roles = listOf("OWNER", "KYC_OPERATOR", "PAYMENT_OPERATOR", "ADMIN", "INTEGRATION", "DEMO_OPERATOR")
        roles.forEach { role ->
            val principalId = createPrincipal(role.lowercase(), listOf(role))
            val loginResponse = login(principalId)
            val token = jsonMapper.readTree(loginResponse.body()).get("sessionToken").asString()

            val response = request("GET", "/api/v1/admin/audit-events", token = token)

            if (role == "ADMIN") {
                assertThat(response.statusCode()).isEqualTo(200)
                val body = jsonMapper.readTree(response.body())
                assertThat(body.has("items")).isTrue()
                assertThat(body.has("nextCursor")).isTrue()
            } else {
                assertErrorResponse(response, 403, "ACCESS_DENIED")
            }
        }
    }

    @Test
    fun `admin can filter audit events and changes are returned as json`() {
        val principalId = createPrincipal("admin", listOf("ADMIN"))
        val token = tokenFor(principalId)
        val suffix = UUID.randomUUID().toString()
        val action = "test.filter.$suffix"
        val firstId = UUID.randomUUID()
        val secondId = UUID.randomUUID()
        val firstOccurredAt = Instant.now().minusSeconds(120).truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
        val secondOccurredAt = Instant.now().minusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
        insertAuditEvent(
            id = firstId,
            actorId = principalId,
            action = action,
            entityType = "wallet_owner",
            entityReference = "owner-$suffix",
            requestId = "req-$suffix",
            reasonCode = "TEST_REASON",
            changes = """{"source":"test","count":2}""",
            occurredAt = firstOccurredAt,
        )
        insertAuditEvent(
            id = secondId,
            actorId = UUID.fromString("00000000-0000-0000-0000-000000000001"),
            action = action,
            entityType = "kyc_application",
            entityReference = "kyc-$suffix",
            requestId = null,
            reasonCode = null,
            changes = "{}",
            occurredAt = secondOccurredAt,
        )

        val allForAction = request("GET", "/api/v1/admin/audit-events?action=$action", token = token)
        assertThat(allForAction.statusCode()).isEqualTo(200)
        val allItems = jsonMapper.readTree(allForAction.body()).get("items")
        assertThat(allItems.size()).isEqualTo(2)
        assertThat(allItems.get(0).get("id").asString()).isEqualTo(secondId.toString())
        assertThat(allItems.get(1).get("id").asString()).isEqualTo(firstId.toString())

        val filtered =
            request(
                "GET",
                "/api/v1/admin/audit-events?action=$action&entityType=wallet_owner&entityReference=owner-$suffix&actorId=$principalId",
                token = token,
            )
        assertThat(filtered.statusCode()).isEqualTo(200)
        val filteredItems = jsonMapper.readTree(filtered.body()).get("items")
        assertThat(filteredItems.size()).isEqualTo(1)
        val item = filteredItems.get(0)
        assertThat(item.get("id").asString()).isEqualTo(firstId.toString())
        assertThat(item.get("actorId").asString()).isEqualTo(principalId.toString())
        assertThat(item.get("action").asString()).isEqualTo(action)
        assertThat(item.get("entityType").asString()).isEqualTo("wallet_owner")
        assertThat(item.get("entityReference").asString()).isEqualTo("owner-$suffix")
        assertThat(item.get("requestId").asString()).isEqualTo("req-$suffix")
        assertThat(item.get("reasonCode").asString()).isEqualTo("TEST_REASON")
        assertThat(item.get("changes").get("source").asString()).isEqualTo("test")
        assertThat(item.get("changes").get("count").asInt()).isEqualTo(2)
        assertThat(OffsetDateTime.parse(item.get("occurredAt").asString()).toInstant()).isEqualTo(firstOccurredAt)

        val timeFiltered =
            request(
                "GET",
                "/api/v1/admin/audit-events?action=$action&occurredFrom=${encode(
                    secondOccurredAt.minusSeconds(10).toString(),
                )}&occurredTo=${encode(secondOccurredAt.plusSeconds(10).toString())}",
                token = token,
            )
        assertThat(timeFiltered.statusCode()).isEqualTo(200)
        val timeItems = jsonMapper.readTree(timeFiltered.body()).get("items")
        assertThat(timeItems.size()).isEqualTo(1)
        assertThat(timeItems.get(0).get("id").asString()).isEqualTo(secondId.toString())
    }

    @Test
    fun `audit cursor pagination is deterministic with tied timestamps`() {
        val principalId = createPrincipal("admin", listOf("ADMIN"))
        val token = tokenFor(principalId)
        val suffix = UUID.randomUUID().toString()
        val action = "test.page.$suffix"
        val occurredAt = Instant.now().minusSeconds(300).truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
        val ids = List(5) { UUID.randomUUID() }
        ids.forEach { eventId ->
            insertAuditEvent(
                id = eventId,
                actorId = principalId,
                action = action,
                entityType = "wallet_owner",
                entityReference = "owner-$suffix",
                requestId = null,
                reasonCode = null,
                changes = "{}",
                occurredAt = occurredAt,
            )
        }
        val expectedOrder = ids.sortedWith(compareByDescending<UUID> { it.toString() })

        val collected = mutableListOf<String>()
        var cursor: String? = null
        var pages = 0
        do {
            val query =
                buildString {
                    append("/api/v1/admin/audit-events?action=$action&limit=2")
                    cursor?.let { value -> append("&cursor=${encode(value)}") }
                }
            val response = request("GET", query, token = token)
            assertThat(response.statusCode()).isEqualTo(200)
            val body = jsonMapper.readTree(response.body())
            val items = body.get("items")
            items.forEach { item -> collected.add(item.get("id").asString()) }
            cursor = if (body.get("nextCursor").isNull) null else body.get("nextCursor").asString()
            pages += 1
        } while (cursor != null && pages < 10)

        assertThat(pages).isEqualTo(3)
        assertThat(collected).containsExactlyElementsOf(expectedOrder.map(UUID::toString))
    }

    @Test
    fun `audit query rejects invalid cursor limit and filters`() {
        val principalId = createPrincipal("admin", listOf("ADMIN"))
        val token = tokenFor(principalId)

        val invalidCursor = request("GET", "/api/v1/admin/audit-events?cursor=not-valid", token = token)
        assertErrorResponse(invalidCursor, 400, "INVALID_REQUEST")
        assertThat(errorBody(invalidCursor).get("fieldErrors").has("cursor")).isTrue()

        val invalidLowLimit = request("GET", "/api/v1/admin/audit-events?limit=0", token = token)
        assertErrorResponse(invalidLowLimit, 400, "INVALID_REQUEST")
        assertThat(errorBody(invalidLowLimit).get("fieldErrors").has("limit")).isTrue()

        val invalidHighLimit = request("GET", "/api/v1/admin/audit-events?limit=201", token = token)
        assertErrorResponse(invalidHighLimit, 400, "INVALID_REQUEST")
        assertThat(errorBody(invalidHighLimit).get("fieldErrors").has("limit")).isTrue()

        val invalidActor = request("GET", "/api/v1/admin/audit-events?actorId=not-a-uuid", token = token)
        assertErrorResponse(invalidActor, 400, "INVALID_REQUEST")
        assertThat(errorBody(invalidActor).get("fieldErrors").has("actorId")).isTrue()

        val invalidFrom = request("GET", "/api/v1/admin/audit-events?occurredFrom=not-a-time", token = token)
        assertErrorResponse(invalidFrom, 400, "INVALID_REQUEST")
        assertThat(errorBody(invalidFrom).get("fieldErrors").has("occurredFrom")).isTrue()
    }

    @Test
    fun `reading audit events records an audit event with request id`() {
        val principalId = createPrincipal("admin", listOf("ADMIN"))
        val token = tokenFor(principalId)

        val response =
            request("GET", "/api/v1/admin/audit-events?action=test.nonexistent.${UUID.randomUUID()}", token = token)

        assertThat(response.statusCode()).isEqualTo(200)
        val requestId = response.headers().firstValue("X-Request-Id").get()
        val events =
            jdbcTemplate.query(
                """
                SELECT entity_type, entity_reference FROM audit.audit_event
                WHERE actor_id = ? AND action = 'audit_events.read' AND request_id = ?
                """.trimIndent(),
                { rs, _ -> rs.getString("entity_type") to rs.getString("entity_reference") },
                principalId,
                requestId,
            )
        assertThat(events).containsExactly("audit_event" to "*")
    }

    @Test
    fun `integration client requires explicit walletOwnerId and permission for action`() {
        val principalId = createPrincipal("integration", listOf("INTEGRATION"), kind = "CLIENT")
        val token = tokenFor(principalId)
        val permittedOwnerId = UUID.randomUUID()
        val otherOwnerId = UUID.randomUUID()
        val action = "view_operation"
        jdbcTemplate.update(
            """
            INSERT INTO identity.integration_action_permission (principal_id, wallet_owner_id, action)
            VALUES (?, ?, ?)
            """.trimIndent(),
            principalId,
            permittedOwnerId,
            action,
        )

        val allowed =
            request(
                "GET",
                "/api/v1/test/integration-actions/$action?walletOwnerId=$permittedOwnerId",
                token = token,
            )
        assertThat(allowed.statusCode()).isEqualTo(200)

        val deniedOtherOwner =
            request(
                "GET",
                "/api/v1/test/integration-actions/$action?walletOwnerId=$otherOwnerId",
                token = token,
            )
        assertErrorResponse(deniedOtherOwner, 403, "ACCESS_DENIED")

        val missingOwnerId = request("GET", "/api/v1/test/integration-actions/$action", token = token)
        assertErrorResponse(missingOwnerId, 400, "INVALID_REQUEST")
        assertThat(errorBody(missingOwnerId).get("fieldErrors").has("walletOwnerId")).isTrue()

        val authorizedCount =
            jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM audit.audit_event
                WHERE actor_id = ? AND action = 'integration.action_authorized'
                  AND entity_type = 'wallet_owner' AND entity_reference = ?
                  AND changes ->> 'action' = ?
                """.trimIndent(),
                Int::class.java,
                principalId,
                permittedOwnerId.toString(),
                action,
            )
        assertThat(authorizedCount).isEqualTo(1)
        val permissionDeniedCount =
            jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM audit.audit_event
                WHERE actor_id = ? AND action = 'integration.action_denied'
                  AND reason_code = 'PERMISSION_MISSING' AND entity_reference = ?
                """.trimIndent(),
                Int::class.java,
                principalId,
                otherOwnerId.toString(),
            )
        assertThat(permissionDeniedCount).isEqualTo(1)
        val ownerRequiredCount =
            jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM audit.audit_event
                WHERE actor_id = ? AND action = 'integration.action_denied'
                  AND reason_code = 'WALLET_OWNER_ID_REQUIRED' AND entity_reference = 'unknown'
                """.trimIndent(),
                Int::class.java,
                principalId,
            )
        assertThat(ownerRequiredCount).isEqualTo(1)
    }

    @Test
    fun `integration authorization guard is a no-op for non integration principals`() {
        val principalId = createPrincipal("owner", listOf("OWNER"))
        val token = tokenFor(principalId)

        val response = request("GET", "/api/v1/test/integration-actions/view_operation", token = token)

        assertThat(response.statusCode()).isEqualTo(200)
    }

    @Test
    fun `V3 migration grants integration permission storage access`() {
        val migrator = PostgresTestContainer.newMigratorJdbcTemplate()
        val tableExists =
            migrator.queryForObject(
                """
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = 'identity' AND table_name = 'integration_action_permission'
                """.trimIndent(),
                Int::class.java,
            )
        assertThat(tableExists).isEqualTo(1)
        assertThat(
            migrator.queryForObject(
                "SELECT has_table_privilege('vibewallet_app', 'identity.integration_action_permission', 'SELECT')",
                Boolean::class.java,
            ),
        ).isTrue()
        assertThat(
            migrator.queryForObject(
                "SELECT has_table_privilege('vibewallet_app', 'identity.integration_action_permission', 'INSERT')",
                Boolean::class.java,
            ),
        ).isTrue()
        assertThat(
            migrator.queryForObject(
                "SELECT has_table_privilege('vibewallet_app', 'identity.integration_action_permission', 'DELETE')",
                Boolean::class.java,
            ),
        ).isTrue()
        assertThat(
            migrator.queryForObject(
                "SELECT has_table_privilege('vibewallet_readonly', 'identity.integration_action_permission', 'SELECT')",
                Boolean::class.java,
            ),
        ).isTrue()
    }

    private fun createPrincipal(
        label: String,
        roles: List<String>,
        enabled: Boolean = true,
        kind: String = "HUMAN",
    ): UUID {
        val principalId = UUID.randomUUID()
        val subject = "$label-${UUID.randomUUID()}"
        jdbcTemplate.update(
            "INSERT INTO identity.security_principal (id, kind, external_subject, enabled) VALUES (?, ?, ?, ?)",
            principalId,
            kind,
            subject,
            enabled,
        )
        jdbcTemplate.update(
            "INSERT INTO identity.login_credential (principal_id, secret_hash) VALUES (?, ?)",
            principalId,
            BCRYPT_PASSWORD_HASH,
        )
        roles.forEach { role ->
            jdbcTemplate.update(
                "INSERT INTO identity.principal_role_grant (principal_id, role) VALUES (?, ?)",
                principalId,
                role,
            )
        }
        return principalId
    }

    private fun loginFor(principalId: UUID): String =
        requireNotNull(
            jdbcTemplate.queryForObject(
                "SELECT external_subject FROM identity.security_principal WHERE id = ?",
                String::class.java,
                principalId,
            ),
        )

    private fun tokenFor(principalId: UUID): String =
        jsonMapper.readTree(login(principalId).body()).get("sessionToken").asString()

    private fun login(principalId: UUID): HttpResponse<String> {
        val response = postJson("/api/v1/sessions", """{"login":"${loginFor(principalId)}","password":"password"}""")
        assertThat(response.statusCode()).isEqualTo(200)
        return response
    }

    private fun postJson(
        path: String,
        body: String,
    ): HttpResponse<String> = request("POST", path, body = body)

    private fun request(
        method: String,
        path: String,
        body: String? = null,
        token: String? = null,
    ): HttpResponse<String> {
        val builder =
            HttpRequest
                .newBuilder()
                .uri(URI.create("http://localhost:$port$path"))
                .timeout(Duration.ofSeconds(10))
        if (token != null) {
            builder.header("Authorization", "Bearer $token")
        }
        if (body != null) {
            builder.header("Content-Type", "application/json")
            builder.method(method, HttpRequest.BodyPublishers.ofString(body))
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody())
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun assertErrorResponse(
        response: HttpResponse<String>,
        expectedStatus: Int,
        expectedCode: String,
    ) {
        assertThat(response.statusCode()).isEqualTo(expectedStatus)
        val contentType = response.headers().firstValue("Content-Type").orElse("")
        assertThat(contentType).contains("application/json")
        val requestId = response.headers().firstValue("X-Request-Id").orElse("")
        assertThat(requestId).isNotBlank()
        val body = errorBody(response)
        assertThat(body.get("code").asString()).isEqualTo(expectedCode)
        assertThat(body.get("message").asString()).isNotBlank()
        assertThat(body.get("requestId").asString()).isEqualTo(requestId)
    }

    private fun errorBody(response: HttpResponse<String>): JsonNode = jsonMapper.readTree(response.body())

    private fun latestSessionDigest(principalId: UUID): ByteArray =
        jdbcTemplate.queryForObject(
            """
            SELECT token_digest FROM identity.login_session
            WHERE principal_id = ? ORDER BY created_at DESC LIMIT 1
            """.trimIndent(),
            ByteArray::class.java,
            principalId,
        )!!

    private fun latestSessionRevokedAt(principalId: UUID): Timestamp? =
        jdbcTemplate
            .query(
                """
                SELECT revoked_at FROM identity.login_session
                WHERE principal_id = ? ORDER BY created_at DESC LIMIT 1
                """.trimIndent(),
                { rs, _ -> rs.getTimestamp("revoked_at") },
                principalId,
            ).firstOrNull()

    private fun sessionCount(principalId: UUID): Int =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM identity.login_session WHERE principal_id = ?",
            Int::class.java,
            principalId,
        )!!

    private fun insertAuditEvent(
        id: UUID,
        actorId: UUID,
        action: String,
        entityType: String,
        entityReference: String,
        requestId: String?,
        reasonCode: String?,
        changes: String,
        occurredAt: Instant,
    ) {
        jdbcTemplate.update(
            """
            INSERT INTO audit.audit_event
                (id, actor_id, action, entity_type, entity_reference, request_id, reason_code, changes, occurred_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)
            """.trimIndent(),
            id,
            actorId,
            action,
            entityType,
            entityReference,
            requestId,
            reasonCode,
            changes,
            Timestamp.from(occurredAt),
        )
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20")

    private fun newRawToken(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun sha256(value: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8))

    @TestConfiguration
    internal class TestIntegrationControllerConfiguration {
        @Bean
        fun integrationTestController(authorization: IntegrationActionAuthorization): IntegrationTestController =
            IntegrationTestController(authorization)
    }

    @RestController
    internal class IntegrationTestController(
        private val authorization: IntegrationActionAuthorization,
    ) {
        @GetMapping("/api/v1/test/integration-actions/{action}")
        fun authorizeAction(
            @PathVariable action: String,
            @RequestParam(required = false) walletOwnerId: UUID?,
        ): Map<String, Any?> {
            authorization.authorize(action, walletOwnerId)
            return mapOf(
                "action" to action,
                "walletOwnerId" to walletOwnerId?.toString(),
            )
        }
    }

    companion object {
        private const val BCRYPT_PASSWORD_HASH =
            "{bcrypt}\$2a\$10\$dXJ3SW6G7P50lGmMkkmwe." +
                "20cQQubK3.HZWzG3YB1tlRy.fqvM/BG"

        @JvmStatic
        @DynamicPropertySource
        fun configureDataSource(registry: DynamicPropertyRegistry) {
            PostgresTestContainer.registerProperties(registry)
        }
    }
}
