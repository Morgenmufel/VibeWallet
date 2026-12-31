package com.vibewallet.ledger

import com.vibewallet.PostgresTestContainer
import com.vibewallet.identity.SecurityRoleCatalog
import com.vibewallet.identity.SecurityRoleCode
import com.vibewallet.owners.WalletOwnerTypeCatalog
import com.vibewallet.settlement.SupportedCountryCatalog
import com.vibewallet.wallets.WalletCurrencyCatalog
import com.zaxxer.hikari.HikariDataSource
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.catchThrowable
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.transaction.support.TransactionTemplate
import vibewallet.jooq.ledger.tables.references.LEDGER_ACCOUNT_BALANCE
import java.sql.SQLException
import java.time.LocalDate
import java.util.UUID

@SpringBootTest
class FlywaySchemaAndLedgerIntegrationTest {
    @Autowired
    private lateinit var dslContext: DSLContext

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    private lateinit var securityRoleCatalog: SecurityRoleCatalog

    @Autowired
    private lateinit var walletOwnerTypeCatalog: WalletOwnerTypeCatalog

    @Autowired
    private lateinit var supportedCountryCatalog: SupportedCountryCatalog

    @Autowired
    private lateinit var walletCurrencyCatalog: WalletCurrencyCatalog

    @Autowired
    private lateinit var ledgerJournalGateway: LedgerJournalGateway

    @Test
    fun `flyway migration deploys all 10 schemas, seed catalogs, and SYSTEM principal`() {
        val schemas =
            dslContext
                .fetch(
                    """
                    SELECT schema_name
                    FROM information_schema.schemata
                    WHERE schema_name IN (
                        'identity', 'owners', 'kyc', 'wallets', 'ledger',
                        'pricing', 'operations', 'settlement', 'bank_stub', 'audit'
                    )
                    """.trimIndent(),
                ).getValues("schema_name", String::class.java)

        assertThat(schemas).containsExactlyInAnyOrder(
            "identity",
            "owners",
            "kyc",
            "wallets",
            "ledger",
            "pricing",
            "operations",
            "settlement",
            "bank_stub",
            "audit",
        )

        val roles = securityRoleCatalog.findAll()
        assertThat(roles.map { it.code }).containsExactlyInAnyOrderElementsOf(SecurityRoleCode.entries)

        val systemPrincipalSubject =
            jdbcTemplate.queryForObject(
                """
                SELECT external_subject
                FROM identity.security_principal
                WHERE id = ? AND kind = 'SYSTEM' AND enabled = true
                """.trimIndent(),
                String::class.java,
                SYSTEM_PRINCIPAL_ID,
            )
        assertThat(systemPrincipalSubject).isEqualTo("system:core")

        val countries = supportedCountryCatalog.findEnabledCountries()
        assertThat(countries).anySatisfy { country ->
            assertThat(country.code).isEqualTo("RU")
            assertThat(country.defaultCurrencyCode).isEqualTo("RUB")
        }

        val ownerTypes = walletOwnerTypeCatalog.findEnabledWalletOwnerTypes()
        assertThat(ownerTypes).anySatisfy { ownerType ->
            assertThat(ownerType.code).isEqualTo("INDIVIDUAL")
            assertThat(ownerType.personalRegistrationEnabled).isTrue()
        }

        val currencies = walletCurrencyCatalog.findAllEnabled()
        assertThat(currencies).hasSize(10)
        assertThat(currencies.associate { it.code to it.minorUnitScale }).containsExactlyInAnyOrderEntriesOf(
            mapOf(
                "USD" to 2,
                "EUR" to 2,
                "RUB" to 2,
                "BYN" to 2,
                "GBP" to 2,
                "CHF" to 2,
                "CNY" to 2,
                "KZT" to 2,
                "JPY" to 0,
                "KWD" to 3,
            ),
        )

        assertSqlState(SQL_STATE_FOREIGN_KEY_VIOLATION) {
            jdbcTemplate.update(
                """
                INSERT INTO settlement.external_bank (id, country_code, bank_code, name)
                VALUES (?, 'ZZ', 'UNKNOWN_BANK', 'Invalid Country Bank')
                """.trimIndent(),
                UUID.randomUUID(),
            )
        }
    }

    @Test
    fun `ledger stored procedures enforce double entry, FX balance, constraints, and append-only triggers`() {
        val fixture = createWalletAndOperationFixture()
        val rub = CurrencyCode("RUB")
        val usd = CurrencyCode("USD")

        val rubWalletAccountId = UUID.randomUUID()
        val usdWalletAccountId = UUID.randomUUID()
        val rubClearingAccountId = UUID.randomUUID()
        val rubFxPositionAccountId = UUID.randomUUID()
        val usdFxPositionAccountId = UUID.randomUUID()

        ledgerJournalGateway.createWalletLedgerAccount(
            ledgerAccountId = rubWalletAccountId,
            currencyCode = rub,
            walletId = fixture.rubWalletId,
            purpose = WalletLedgerAccountPurpose.WALLET_AVAILABLE,
        )
        ledgerJournalGateway.createWalletLedgerAccount(
            ledgerAccountId = usdWalletAccountId,
            currencyCode = usd,
            walletId = fixture.usdWalletId,
            purpose = WalletLedgerAccountPurpose.WALLET_AVAILABLE,
        )
        ledgerJournalGateway.createSystemLedgerAccount(
            ledgerAccountId = rubClearingAccountId,
            currencyCode = rub,
            purpose = SystemLedgerAccountPurpose.BANK_CLEARING,
            systemShard = nextSystemShard(rub, SystemLedgerAccountPurpose.BANK_CLEARING),
        )
        ledgerJournalGateway.createSystemLedgerAccount(
            ledgerAccountId = rubFxPositionAccountId,
            currencyCode = rub,
            purpose = SystemLedgerAccountPurpose.FX_POSITION,
            systemShard = nextSystemShard(rub, SystemLedgerAccountPurpose.FX_POSITION),
        )
        ledgerJournalGateway.createSystemLedgerAccount(
            ledgerAccountId = usdFxPositionAccountId,
            currencyCode = usd,
            purpose = SystemLedgerAccountPurpose.FX_POSITION,
            systemShard = nextSystemShard(usd, SystemLedgerAccountPurpose.FX_POSITION),
        )

        val depositTxId = UUID.randomUUID()
        ledgerJournalGateway.recordJournalTransaction(
            journalTransactionId = depositTxId,
            monetaryOperationId = fixture.operationId,
            stage = JournalTransactionStage.POST,
            postings =
                listOf(
                    LedgerPosting(rubClearingAccountId, rub, PostingDirection.DEBIT, 10_000L),
                    LedgerPosting(rubWalletAccountId, rub, PostingDirection.CREDIT, 10_000L),
                ),
        )

        val fxOperationId =
            insertOperation(
                fixture.ownerId,
                fixture.rubWalletId,
                fixture.principalId,
                "FX",
                "RUB",
                1_000L,
            )
        ledgerJournalGateway.recordJournalTransaction(
            journalTransactionId = UUID.randomUUID(),
            monetaryOperationId = fxOperationId,
            stage = JournalTransactionStage.POST,
            postings =
                listOf(
                    LedgerPosting(rubWalletAccountId, rub, PostingDirection.DEBIT, 1_000L),
                    LedgerPosting(rubFxPositionAccountId, rub, PostingDirection.CREDIT, 1_000L),
                    LedgerPosting(usdFxPositionAccountId, usd, PostingDirection.DEBIT, 12L),
                    LedgerPosting(usdWalletAccountId, usd, PostingDirection.CREDIT, 12L),
                ),
        )

        assertThat(fetchBalanceMinor(rubWalletAccountId)).isEqualTo(9_000L)
        assertThat(fetchBalanceMinor(rubClearingAccountId)).isEqualTo(-10_000L)
        assertThat(fetchBalanceMinor(rubFxPositionAccountId)).isEqualTo(1_000L)
        assertThat(fetchBalanceMinor(usdFxPositionAccountId)).isEqualTo(-12L)
        assertThat(fetchBalanceMinor(usdWalletAccountId)).isEqualTo(12L)

        assertSqlState(SQL_STATE_CHECK_VIOLATION) {
            ledgerJournalGateway.recordJournalTransaction(
                journalTransactionId = UUID.randomUUID(),
                monetaryOperationId = fixture.operationId,
                stage = JournalTransactionStage.RESERVE,
                postings =
                    listOf(
                        LedgerPosting(rubWalletAccountId, rub, PostingDirection.DEBIT, 500L),
                        LedgerPosting(rubClearingAccountId, rub, PostingDirection.CREDIT, 400L),
                    ),
            )
        }

        assertSqlState(SQL_STATE_CHECK_VIOLATION) {
            ledgerJournalGateway.recordJournalTransaction(
                journalTransactionId = UUID.randomUUID(),
                monetaryOperationId = fixture.operationId,
                stage = JournalTransactionStage.CAPTURE,
                postings =
                    listOf(
                        LedgerPosting(rubWalletAccountId, rub, PostingDirection.DEBIT, 9_001L),
                        LedgerPosting(rubClearingAccountId, rub, PostingDirection.CREDIT, 9_001L),
                    ),
            )
        }

        assertSqlState(SQL_STATE_FOREIGN_KEY_VIOLATION) {
            ledgerJournalGateway.recordJournalTransaction(
                journalTransactionId = UUID.randomUUID(),
                monetaryOperationId = fixture.operationId,
                stage = JournalTransactionStage.RELEASE,
                postings =
                    listOf(
                        LedgerPosting(rubWalletAccountId, usd, PostingDirection.DEBIT, 100L),
                        LedgerPosting(usdFxPositionAccountId, usd, PostingDirection.CREDIT, 100L),
                    ),
            )
        }

        assertSqlState(SQL_STATE_INVALID_PARAMETER_VALUE) {
            jdbcTemplate.queryForObject(
                """
                SELECT ledger.record_journal_transaction(
                    ?, ?, 'RETURN',
                    ARRAY[ARRAY[?::uuid, ?::uuid]],
                    ARRAY['RUB', 'RUB']::varchar(3)[],
                    ARRAY['DEBIT', 'CREDIT']::text[],
                    ARRAY[100, 100]::bigint[]
                )
                """.trimIndent(),
                UUID::class.java,
                UUID.randomUUID(),
                fixture.operationId,
                rubWalletAccountId,
                rubClearingAccountId,
            )
        }

        val auditEventId = UUID.randomUUID()
        jdbcTemplate.update(
            """
            INSERT INTO audit.audit_event (id, actor_id, action, entity_type, entity_reference, changes)
            VALUES (?, ?, 'TEST_EVENT', 'TEST', 'test-ref', '{}'::jsonb)
            """.trimIndent(),
            auditEventId,
            fixture.principalId,
        )

        jdbcTemplate.update(
            """
            INSERT INTO operations.operation_state_transition (
                monetary_operation_id, sequence_no, previous_operation_state,
                new_operation_state, actor_id, reason_code
            ) VALUES (?, 1, NULL, 'ACCEPTED', ?, 'TEST_CREATED')
            """.trimIndent(),
            fixture.operationId,
            fixture.principalId,
        )

        val migratorJdbc = PostgresTestContainer.newMigratorJdbcTemplate()
        val migratorTx = PostgresTestContainer.newMigratorTransactionTemplate()

        fun assertMigratorImmutableSqlState(action: () -> Unit) {
            migratorTx.executeWithoutResult { status ->
                status.setRollbackOnly()
                assertSqlState(SQL_STATE_OBJECT_NOT_IN_PREREQUISITE_STATE, action)
            }
        }

        assertMigratorImmutableSqlState {
            migratorJdbc.update(
                "UPDATE ledger.journal_transaction SET stage = 'RESERVE' WHERE id = ?",
                depositTxId,
            )
        }
        assertMigratorImmutableSqlState {
            migratorJdbc.update(
                "DELETE FROM ledger.ledger_posting WHERE journal_transaction_id = ?",
                depositTxId,
            )
        }
        assertMigratorImmutableSqlState {
            migratorJdbc.execute("TRUNCATE TABLE ledger.journal_transaction CASCADE")
        }
        assertMigratorImmutableSqlState {
            migratorJdbc.execute("TRUNCATE TABLE ledger.ledger_posting")
        }
        assertMigratorImmutableSqlState {
            migratorJdbc.update(
                "UPDATE audit.audit_event SET action = 'MUTATED' WHERE id = ?",
                auditEventId,
            )
        }
        assertMigratorImmutableSqlState {
            migratorJdbc.execute("TRUNCATE TABLE audit.audit_event")
        }
        assertMigratorImmutableSqlState {
            migratorJdbc.update(
                "UPDATE operations.operation_state_transition SET reason_code = 'MUTATED' " +
                    "WHERE monetary_operation_id = ?",
                fixture.operationId,
            )
        }
        assertMigratorImmutableSqlState {
            migratorJdbc.update(
                "DELETE FROM operations.operation_state_transition WHERE monetary_operation_id = ?",
                fixture.operationId,
            )
        }
        assertMigratorImmutableSqlState {
            migratorJdbc.execute("TRUNCATE TABLE operations.operation_state_transition")
        }
    }

    @Test
    fun `database roles enforce least privilege for a custom runtime login and the read-only role`() {
        val fixture = createWalletAndOperationFixture()
        val usd = CurrencyCode("USD")
        val walletAccountId = UUID.randomUUID()
        val systemAccountId = UUID.randomUUID()

        assertRuntimeWriteDenied {
            jdbcTemplate.update(
                """
                INSERT INTO ledger.journal_transaction (id, monetary_operation_id, stage)
                VALUES (?, ?, 'POST')
                """.trimIndent(),
                UUID.randomUUID(),
                fixture.operationId,
            )
        }

        assertRuntimeWriteDenied {
            jdbcTemplate.update(
                "UPDATE ledger.ledger_account_balance SET balance_minor = 999999 WHERE ledger_account_id = ?",
                walletAccountId,
            )
        }

        assertRuntimeWriteDenied {
            jdbcTemplate.update("DELETE FROM audit.audit_event WHERE id = ?", UUID.randomUUID())
        }

        assertRuntimeWriteDenied {
            jdbcTemplate.update("DELETE FROM operations.monetary_operation WHERE id = ?", fixture.operationId)
        }

        assertRuntimeWriteDenied {
            jdbcTemplate.update("DELETE FROM kyc.kyc_decision WHERE kyc_application_id = ?", UUID.randomUUID())
        }

        assertRuntimeWriteDenied {
            jdbcTemplate.update("DELETE FROM pricing.operation_fee_rate WHERE id = ?", UUID.randomUUID())
        }

        assertRuntimeWriteDenied {
            jdbcTemplate.update(
                "INSERT INTO identity.security_role (code, label, description) VALUES ('OWNER', 'X', 'Y')",
            )
        }

        assertRuntimeWriteDenied {
            jdbcTemplate.update("UPDATE settlement.supported_country SET name = 'X' WHERE code = 'RU'")
        }

        assertRuntimeWriteDenied {
            jdbcTemplate.update(
                "UPDATE wallets.wallet SET wallet_number = 'MUTATED' WHERE id = ?",
                fixture.usdWalletId,
            )
        }

        transactionTemplate.executeWithoutResult {
            ledgerJournalGateway.createWalletLedgerAccount(
                ledgerAccountId = walletAccountId,
                currencyCode = usd,
                walletId = fixture.usdWalletId,
                purpose = WalletLedgerAccountPurpose.WALLET_AVAILABLE,
            )
            ledgerJournalGateway.createSystemLedgerAccount(
                ledgerAccountId = systemAccountId,
                currencyCode = usd,
                purpose = SystemLedgerAccountPurpose.BANK_CLEARING,
                systemShard = nextSystemShard(usd, SystemLedgerAccountPurpose.BANK_CLEARING),
            )
            ledgerJournalGateway.recordJournalTransaction(
                journalTransactionId = UUID.randomUUID(),
                monetaryOperationId = fixture.operationId,
                stage = JournalTransactionStage.POST,
                postings =
                    listOf(
                        LedgerPosting(systemAccountId, usd, PostingDirection.DEBIT, 2_500L),
                        LedgerPosting(walletAccountId, usd, PostingDirection.CREDIT, 2_500L),
                    ),
            )
        }

        assertThat(fetchBalanceMinor(walletAccountId)).isEqualTo(2_500L)

        val migratorJdbc = PostgresTestContainer.newMigratorJdbcTemplate()
        val migratorTx = PostgresTestContainer.newMigratorTransactionTemplate()

        val readonlyVisibleCurrencies =
            migratorTx.execute { status ->
                status.setRollbackOnly()
                migratorJdbc.execute("SET LOCAL ROLE vibewallet_readonly")
                migratorJdbc.queryForObject("SELECT COUNT(*) FROM wallets.wallet_currency", Int::class.java)
            }
        assertThat(readonlyVisibleCurrencies).isEqualTo(10)

        migratorTx.executeWithoutResult { status ->
            status.setRollbackOnly()
            migratorJdbc.execute("SET LOCAL ROLE vibewallet_readonly")
            assertSqlState(SQL_STATE_INSUFFICIENT_PRIVILEGE) {
                migratorJdbc.update(
                    "INSERT INTO wallets.wallet_currency (code, name, minor_unit_scale) VALUES ('ZZZ', 'Nope', 2)",
                )
            }
        }

        migratorTx.executeWithoutResult { status ->
            status.setRollbackOnly()
            migratorJdbc.execute("SET LOCAL ROLE vibewallet_readonly")
            assertSqlState(SQL_STATE_INSUFFICIENT_PRIVILEGE) {
                migratorJdbc.queryForObject(
                    "SELECT ledger.create_ledger_account(?, 'USD', NULL, 'BANK_CLEARING', 99::smallint)",
                    UUID::class.java,
                    UUID.randomUUID(),
                )
            }
        }
    }

    @Test
    fun `journal applies a wide system account delta when final balances fit in bigint`() {
        val fixture = createWalletAndOperationFixture()
        val rub = CurrencyCode("RUB")
        val creditAccountId = UUID.randomUUID()
        val debitAccountId = UUID.randomUUID()
        val accountPurpose = SystemLedgerAccountPurpose.BANK_CLEARING
        val startingSystemShard = nextSystemShard(rub, accountPurpose)
        val journalTransactionId = UUID.randomUUID()

        ledgerJournalGateway.createSystemLedgerAccount(creditAccountId, rub, accountPurpose, startingSystemShard)
        ledgerJournalGateway.createSystemLedgerAccount(
            debitAccountId,
            rub,
            accountPurpose,
            (startingSystemShard + 1).toShort(),
        )
        ledgerJournalGateway.recordJournalTransaction(
            journalTransactionId = UUID.randomUUID(),
            monetaryOperationId = fixture.operationId,
            stage = JournalTransactionStage.POST,
            postings =
                listOf(
                    LedgerPosting(creditAccountId, rub, PostingDirection.DEBIT, 1L),
                    LedgerPosting(debitAccountId, rub, PostingDirection.CREDIT, 1L),
                ),
        )

        ledgerJournalGateway.recordJournalTransaction(
            journalTransactionId = journalTransactionId,
            monetaryOperationId = fixture.operationId,
            stage = JournalTransactionStage.RETURN,
            postings =
                listOf(
                    LedgerPosting(creditAccountId, rub, PostingDirection.CREDIT, Long.MAX_VALUE),
                    LedgerPosting(creditAccountId, rub, PostingDirection.CREDIT, 1L),
                    LedgerPosting(debitAccountId, rub, PostingDirection.DEBIT, Long.MAX_VALUE),
                    LedgerPosting(debitAccountId, rub, PostingDirection.DEBIT, 1L),
                ),
        )

        assertThat(fetchBalanceMinor(creditAccountId)).isEqualTo(Long.MAX_VALUE)
        assertThat(fetchBalanceMinor(debitAccountId)).isEqualTo(-Long.MAX_VALUE)
        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ledger.ledger_posting WHERE journal_transaction_id = ?",
                Int::class.java,
                journalTransactionId,
            ),
        ).isEqualTo(4)
    }

    @Test
    fun `runtime connection check rejects the database owner`() {
        val runtimeRoleCheck = (jdbcTemplate.dataSource as HikariDataSource).connectionInitSql
        val migratorJdbc = PostgresTestContainer.newMigratorJdbcTemplate()

        assertSqlState(SQL_STATE_INSUFFICIENT_PRIVILEGE) {
            migratorJdbc.execute(runtimeRoleCheck)
        }
    }

    private fun assertRuntimeWriteDenied(action: () -> Unit) {
        transactionTemplate.executeWithoutResult { transaction ->
            transaction.setRollbackOnly()
            assertSqlState(SQL_STATE_INSUFFICIENT_PRIVILEGE, action)
        }
    }

    private fun assertSqlState(
        expectedSqlState: String,
        action: () -> Unit,
    ) {
        val thrown = catchThrowable { action() }
        requireNotNull(thrown) {
            "Expected SQLException with SQLState $expectedSqlState, but nothing was thrown"
        }
        val sqlException =
            requireNotNull(findSqlException(thrown)) {
                "Expected SQLException cause for $expectedSqlState, got $thrown"
            }
        assertThat(sqlException.sqlState).isEqualTo(expectedSqlState)
    }

    private fun findSqlException(throwable: Throwable?): SQLException? {
        var current = throwable
        while (current != null) {
            if (current is SQLException) {
                return current
            }
            current = current.cause
        }
        return null
    }

    private fun fetchBalanceMinor(ledgerAccountId: UUID): Long? =
        dslContext
            .select(LEDGER_ACCOUNT_BALANCE.BALANCE_MINOR)
            .from(LEDGER_ACCOUNT_BALANCE)
            .where(LEDGER_ACCOUNT_BALANCE.LEDGER_ACCOUNT_ID.eq(ledgerAccountId))
            .fetchOne(LEDGER_ACCOUNT_BALANCE.BALANCE_MINOR)

    private fun nextSystemShard(
        currencyCode: CurrencyCode,
        purpose: SystemLedgerAccountPurpose,
    ): Short =
        requireNotNull(
            jdbcTemplate.queryForObject(
                """
                SELECT COALESCE(MAX(system_shard), -1) + 1
                FROM ledger.ledger_account
                WHERE currency_code = ? AND purpose = ? AND wallet_id IS NULL
                """.trimIndent(),
                Short::class.java,
                currencyCode.value,
                purpose.name,
            ),
        )

    private fun insertOperation(
        ownerId: UUID,
        walletId: UUID,
        principalId: UUID,
        operationType: String,
        currencyCode: String,
        amountMinor: Long,
    ): UUID {
        val operationId = UUID.randomUUID()
        jdbcTemplate.update(
            """
            INSERT INTO operations.monetary_operation (
                id, wallet_owner_id, operation_type, operation_state, target_wallet_id,
                currency_code, principal_amount_minor, fee_amount_minor, requested_by
            ) VALUES (?, ?, ?, 'ACCEPTED', ?, ?, ?, 0, ?)
            """.trimIndent(),
            operationId,
            ownerId,
            operationType,
            walletId,
            currencyCode,
            amountMinor,
            principalId,
        )
        return operationId
    }

    private fun createWalletAndOperationFixture(): FixtureIds {
        val principalId = UUID.randomUUID()
        val ownerId = UUID.randomUUID()
        val rubWalletId = UUID.randomUUID()
        val usdWalletId = UUID.randomUUID()

        jdbcTemplate.update(
            "INSERT INTO identity.security_principal (id, kind, external_subject) VALUES (?, 'HUMAN', ?)",
            principalId,
            "test-user-$principalId",
        )
        jdbcTemplate.update(
            """
            INSERT INTO owners.wallet_owner (
                id, principal_id, wallet_owner_type_id, full_name, birth_date,
                residence_country, residence_address, phone_e164, wallet_owner_status
            ) VALUES (?, ?, ?, 'Test Owner', ?, 'RU', 'Test Street 1', '+79990000001', 'ACTIVE')
            """.trimIndent(),
            ownerId,
            principalId,
            INDIVIDUAL_OWNER_TYPE_ID,
            LocalDate.of(1995, 5, 15),
        )
        jdbcTemplate.update(
            "INSERT INTO wallets.wallet (id, wallet_number, wallet_owner_id, currency_code) VALUES (?, ?, ?, 'RUB')",
            rubWalletId,
            "VW-${rubWalletId.toString().take(12)}",
            ownerId,
        )
        jdbcTemplate.update(
            "INSERT INTO wallets.wallet (id, wallet_number, wallet_owner_id, currency_code) VALUES (?, ?, ?, 'USD')",
            usdWalletId,
            "VW-${usdWalletId.toString().take(12)}",
            ownerId,
        )
        val operationId = insertOperation(ownerId, rubWalletId, principalId, "DEPOSIT", "RUB", 10_000L)
        return FixtureIds(principalId, ownerId, rubWalletId, usdWalletId, operationId)
    }

    private data class FixtureIds(
        val principalId: UUID,
        val ownerId: UUID,
        val rubWalletId: UUID,
        val usdWalletId: UUID,
        val operationId: UUID,
    )

    companion object {
        private val SYSTEM_PRINCIPAL_ID = UUID.fromString("00000000-0000-0000-0000-000000000001")
        private val INDIVIDUAL_OWNER_TYPE_ID = UUID.fromString("00000000-0000-0000-0000-000000000101")

        private const val SQL_STATE_INVALID_PARAMETER_VALUE = "22023"
        private const val SQL_STATE_FOREIGN_KEY_VIOLATION = "23503"
        private const val SQL_STATE_CHECK_VIOLATION = "23514"
        private const val SQL_STATE_INSUFFICIENT_PRIVILEGE = "42501"
        private const val SQL_STATE_OBJECT_NOT_IN_PREREQUISITE_STATE = "55000"

        @JvmStatic
        @DynamicPropertySource
        fun configureDataSource(registry: DynamicPropertyRegistry) {
            PostgresTestContainer.registerProperties(registry)
        }
    }
}
