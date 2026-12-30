package com.vibewallet

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.DriverManager
import javax.sql.DataSource

object PostgresTestContainer {
    private const val APP_ROLE_USER = "vibewallet_app"
    private const val APP_ROLE_PASSWORD = "vibewallet_app_test_password"

    private val container: PostgreSQLContainer =
        PostgreSQLContainer("postgres:18-alpine").apply {
            withDatabaseName("vibewallet_test")
            withUsername("vibewallet_migrator")
            withPassword("vibewallet_test_password")
            start()
            ensureAppLoginRole(this)
        }

    private val migratorDataSource: DataSource by lazy {
        DriverManagerDataSource(container.jdbcUrl, container.username, container.password)
    }

    fun registerProperties(registry: DynamicPropertyRegistry) {
        registry.add("spring.datasource.url", container::getJdbcUrl)
        registry.add("spring.datasource.username") { APP_ROLE_USER }
        registry.add("spring.datasource.password") { APP_ROLE_PASSWORD }
        registry.add("spring.flyway.user", container::getUsername)
        registry.add("spring.flyway.password", container::getPassword)
    }

    fun newMigratorJdbcTemplate(): JdbcTemplate = JdbcTemplate(migratorDataSource)

    fun newMigratorTransactionTemplate(): TransactionTemplate =
        TransactionTemplate(DataSourceTransactionManager(migratorDataSource))

    private fun ensureAppLoginRole(postgres: PostgreSQLContainer) {
        DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(
                    """
                    DO ${'$'}${'$'}
                    BEGIN
                        IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '$APP_ROLE_USER') THEN
                            CREATE ROLE $APP_ROLE_USER WITH LOGIN PASSWORD '$APP_ROLE_PASSWORD'
                                NOSUPERUSER NOCREATEDB NOCREATEROLE;
                        END IF;
                    END
                    ${'$'}${'$'};
                    """.trimIndent(),
                )
            }
        }
    }
}
