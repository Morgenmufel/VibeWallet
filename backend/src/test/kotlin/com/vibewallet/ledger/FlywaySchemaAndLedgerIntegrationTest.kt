package com.vibewallet.ledger

import com.vibewallet.PostgresTestContainer
import com.vibewallet.identity.SecurityRoleCatalog
import com.vibewallet.identity.SecurityRoleCode
import com.vibewallet.owners.OwnerReferenceCatalog
import com.vibewallet.wallets.WalletCurrencyCatalog
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataAccessException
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
    private lateinit var ownerReferenceCatalog: OwnerReferenceCatalog

    @Autowired
    private lateinit var walletCurrencyCatalog: WalletCurrencyCatalog

    @Autowired
    private lateinit var ledgerJournalGateway: LedgerJournalGateway

    @Test
    fun `flyway migration deploys all 10 schemas and seed catalogs`() {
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

        val countries = ownerReferenceCatalog.findEnabledCountries()
        assertThat(countries).anySatisfy { country ->
            assertThat(country.code).isEqualTo("RU")
            assertThat(country.defaultCurrencyCode).isEqualTo("RUB")
        }

        val ownerTypes = ownerReferenceCatalog.findEnabledOwnerTypes()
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
    }

    @Test
    fun `ledger stored procedures enforce double entry balance, non-negative wallet balance, and append-only audit`() {
        val fixture = createWalletAndOperationFixture()

        val walletAvailableAccountId = UUID.randomUUID()
        val bankClearingAccountId = UUID.randomUUID()
        ledgerJournalGateway.createWalletAccount(
            ledgerAccountId = walletAvailableAccountId,
            currencyCode = "RUB",
            walletId = fixture.walletId,
            purpose = LedgerAccountPurpose.WALLET_AVAILABLE,
        )
        ledgerJournalGateway.createSystemAccount(
            ledgerAccountId = bankClearingAccountId,
            currencyCode = "RUB",
            purpose = LedgerAccountPurpose.BANK_CLEARING,
            systemShard = 0,
        )

        val depositTxId = UUID.randomUUID()
        ledgerJournalGateway.recordJournalTransaction(
            journalTransactionId = depositTxId,
            monetaryOperationId = fixture.operationId,
            stage = JournalTransactionStage.POST,
            postings =
                listOf(
                    JournalPostingLine(bankClearingAccountId, "RUB", PostingDirection.DEBIT, 10_000L),
                    JournalPostingLine(walletAvailableAccountId, "RUB", PostingDirection.CREDIT, 10_000L),
                ),
        )

        val walletBalance =
            dslContext
                .select(LEDGER_ACCOUNT_BALANCE.BALANCE_MINOR)
                .from(LEDGER_ACCOUNT_BALANCE)
                .where(LEDGER_ACCOUNT_BALANCE.LEDGER_ACCOUNT_ID.eq(walletAvailableAccountId))
                .fetchOne(LEDGER_ACCOUNT_BALANCE.BALANCE_MINOR)
        val clearingBalance =
            dslContext
                .select(LEDGER_ACCOUNT_BALANCE.BALANCE_MINOR)
                .from(LEDGER_ACCOUNT_BALANCE)
                .where(LEDGER_ACCOUNT_BALANCE.LEDGER_ACCOUNT_ID.eq(bankClearingAccountId))
                .fetchOne(LEDGER_ACCOUNT_BALANCE.BALANCE_MINOR)

        assertThat(walletBalance).isEqualTo(10_000L)
        assertThat(clearingBalance).isEqualTo(-10_000L)

        assertThatThrownBy {
            ledgerJournalGateway.recordJournalTransaction(
                journalTransactionId = UUID.randomUUID(),
                monetaryOperationId = fixture.operationId,
                stage = JournalTransactionStage.RESERVE,
                postings =
                    listOf(
                        JournalPostingLine(walletAvailableAccountId, "RUB", PostingDirection.DEBIT, 500L),
                        JournalPostingLine(bankClearingAccountId, "RUB", PostingDirection.CREDIT, 400L),
                    ),
            )
        }.isInstanceOf(DataAccessException::class.java)

        assertThatThrownBy {
            ledgerJournalGateway.recordJournalTransaction(
                journalTransactionId = UUID.randomUUID(),
                monetaryOperationId = fixture.operationId,
                stage = JournalTransactionStage.CAPTURE,
                postings =
                    listOf(
                        JournalPostingLine(walletAvailableAccountId, "RUB", PostingDirection.DEBIT, 10_001L),
                        JournalPostingLine(bankClearingAccountId, "RUB", PostingDirection.CREDIT, 10_001L),
                    ),
            )
        }.isInstanceOf(DataAccessException::class.java)

        assertThatThrownBy {
            jdbcTemplate.update(
                "UPDATE ledger.journal_transaction SET stage = 'RESERVE' WHERE id = ?",
                depositTxId,
            )
        }.isInstanceOf(DataAccessException::class.java)

        assertThatThrownBy {
            jdbcTemplate.update(
                "DELETE FROM ledger.ledger_posting WHERE journal_transaction_id = ?",
                depositTxId,
            )
        }.isInstanceOf(DataAccessException::class.java)

        val auditEventId = UUID.randomUUID()
        jdbcTemplate.update(
            """
            INSERT INTO audit.audit_event (id, actor_id, action, entity_type, entity_reference)
            VALUES (?, ?, 'TEST_EVENT', 'TEST', 'test-ref')
            """.trimIndent(),
            auditEventId,
            fixture.principalId,
        )
        assertThatThrownBy {
            jdbcTemplate.update(
                "UPDATE audit.audit_event SET action = 'MUTATED' WHERE id = ?",
                auditEventId,
            )
        }.isInstanceOf(DataAccessException::class.java)
    }

    @Test
    fun `vibewallet_app role cannot write ledger tables directly and can execute ledger procedures`() {
        val fixture = createWalletAndOperationFixture()
        val walletAccountId = UUID.randomUUID()
        val systemAccountId = UUID.randomUUID()

        transactionTemplate.executeWithoutResult {
            jdbcTemplate.execute("SET LOCAL ROLE vibewallet_app")
            assertThatThrownBy {
                jdbcTemplate.update(
                    """
                    INSERT INTO ledger.journal_transaction (id, monetary_operation_id, stage)
                    VALUES (?, ?, 'POST')
                    """.trimIndent(),
                    UUID.randomUUID(),
                    fixture.operationId,
                )
            }.isInstanceOf(DataAccessException::class.java)
                .hasRootCauseInstanceOf(SQLException::class.java)
        }

        transactionTemplate.executeWithoutResult {
            jdbcTemplate.execute("SET LOCAL ROLE vibewallet_app")
            assertThatThrownBy {
                jdbcTemplate.update(
                    "UPDATE ledger.ledger_account_balance SET balance_minor = 999999",
                )
            }.isInstanceOf(DataAccessException::class.java)
                .hasRootCauseInstanceOf(SQLException::class.java)
        }

        transactionTemplate.executeWithoutResult {
            jdbcTemplate.execute("SET LOCAL ROLE vibewallet_app")
            assertThatThrownBy {
                jdbcTemplate.update("DELETE FROM audit.audit_event")
            }.isInstanceOf(DataAccessException::class.java)
                .hasRootCauseInstanceOf(SQLException::class.java)
        }

        transactionTemplate.executeWithoutResult {
            jdbcTemplate.execute("SET LOCAL ROLE vibewallet_app")
            ledgerJournalGateway.createWalletAccount(
                ledgerAccountId = walletAccountId,
                currencyCode = "USD",
                walletId = fixture.usdWalletId,
                purpose = LedgerAccountPurpose.WALLET_AVAILABLE,
            )
            ledgerJournalGateway.createSystemAccount(
                ledgerAccountId = systemAccountId,
                currencyCode = "USD",
                purpose = LedgerAccountPurpose.BANK_CLEARING,
                systemShard = 1,
            )
            ledgerJournalGateway.recordJournalTransaction(
                journalTransactionId = UUID.randomUUID(),
                monetaryOperationId = fixture.operationId,
                stage = JournalTransactionStage.POST,
                postings =
                    listOf(
                        JournalPostingLine(systemAccountId, "USD", PostingDirection.DEBIT, 2500L),
                        JournalPostingLine(walletAccountId, "USD", PostingDirection.CREDIT, 2500L),
                    ),
            )
        }

        val balance =
            dslContext
                .select(LEDGER_ACCOUNT_BALANCE.BALANCE_MINOR)
                .from(LEDGER_ACCOUNT_BALANCE)
                .where(LEDGER_ACCOUNT_BALANCE.LEDGER_ACCOUNT_ID.eq(walletAccountId))
                .fetchOne(LEDGER_ACCOUNT_BALANCE.BALANCE_MINOR)
        assertThat(balance).isEqualTo(2500L)
    }

    private fun createWalletAndOperationFixture(): FixtureIds {
        val principalId = UUID.randomUUID()
        val ownerId = UUID.randomUUID()
        val rubWalletId = UUID.randomUUID()
        val usdWalletId = UUID.randomUUID()
        val operationId = UUID.randomUUID()
        val ownerTypeId = UUID.fromString("00000000-0000-0000-0000-000000000101")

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
            ownerTypeId,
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
        jdbcTemplate.update(
            """
            INSERT INTO operations.monetary_operation (
                id, wallet_owner_id, operation_type, operation_state, target_wallet_id,
                currency_code, principal_amount_minor, fee_amount_minor, requested_by
            ) VALUES (?, ?, 'DEPOSIT', 'ACCEPTED', ?, 'RUB', 10000, 0, ?)
            """.trimIndent(),
            operationId,
            ownerId,
            rubWalletId,
            principalId,
        )
        return FixtureIds(principalId, rubWalletId, usdWalletId, operationId)
    }

    private data class FixtureIds(
        val principalId: UUID,
        val walletId: UUID,
        val usdWalletId: UUID,
        val operationId: UUID,
    )

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun configureDataSource(registry: DynamicPropertyRegistry) {
            PostgresTestContainer.registerProperties(registry)
        }
    }
}
