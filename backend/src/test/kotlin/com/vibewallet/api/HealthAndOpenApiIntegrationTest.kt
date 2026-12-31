package com.vibewallet.api

import com.vibewallet.PostgresTestContainer
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HealthAndOpenApiIntegrationTest {
    @LocalServerPort
    private var port: Int = 0

    private val jsonMapper: JsonMapper = JsonMapper.builder().build()

    @Test
    fun `health endpoint reports UP against PostgreSQL 18`() {
        val request =
            HttpRequest
                .newBuilder()
                .uri(URI.create("http://localhost:$port/health"))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build()

        val response =
            HttpClient
                .newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build()
                .use { client ->
                    client.send(request, HttpResponse.BodyHandlers.ofString())
                }

        assertThat(response.statusCode()).isEqualTo(200)
        val payload = jsonMapper.readTree(response.body())
        assertThat(payload.get("status").asString()).isEqualTo("UP")
        assertThat(payload.get("database").asString()).isEqualTo("UP")
    }

    @Test
    fun `openapi endpoint serves OpenAPI 3_1 specification including health route`() {
        val request =
            HttpRequest
                .newBuilder()
                .uri(URI.create("http://localhost:$port/v3/api-docs"))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build()

        val response =
            HttpClient
                .newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build()
                .use { client ->
                    client.send(request, HttpResponse.BodyHandlers.ofString())
                }

        assertThat(response.statusCode()).isEqualTo(200)
        val spec = jsonMapper.readTree(response.body())
        assertThat(spec.get("openapi").asString()).startsWith("3.1")
        assertThat(spec.get("info").get("title").asString()).isEqualTo("VibeWallet Core API")
        assertThat(spec.get("paths").has("/health")).isTrue()
        assertThat(spec.get("paths").has("/api/v1/sessions")).isTrue()
        assertThat(spec.get("paths").has("/api/v1/admin/audit-events")).isTrue()
        val bearerScheme = spec.get("components").get("securitySchemes").get("bearerAuth")
        assertThat(bearerScheme.get("type").asString()).isEqualTo("http")
        assertThat(bearerScheme.get("scheme").asString()).isEqualTo("bearer")
    }

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun configureDataSource(registry: DynamicPropertyRegistry) {
            PostgresTestContainer.registerProperties(registry)
        }
    }
}
