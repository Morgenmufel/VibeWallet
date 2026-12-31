package com.vibewallet

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.MountableFile
import javax.sql.DataSource

object PostgresTestContainer {
    private const val APP_ROLE_USER = "vibewallet_test_runtime"
    private const val APP_ROLE_PASSWORD = "vibewallet_app_test_password"

    private val container: PostgreSQLContainer =
        PostgreSQLContainer("postgres:18-alpine").apply {
            withDatabaseName("vibewallet_test")
            withUsername("vibewallet_migrator")
            withPassword("vibewallet_test_password")
            withEnv("POSTGRES_APP_USER", APP_ROLE_USER)
            withEnv("POSTGRES_APP_PASSWORD", APP_ROLE_PASSWORD)
            withCopyFileToContainer(
                MountableFile.forHostPath("../infra/postgres/01-create-roles.sh"),
                "/docker-entrypoint-initdb.d/01-create-roles.sh",
            )
            start()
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
}
