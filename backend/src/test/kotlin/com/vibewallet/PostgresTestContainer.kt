package com.vibewallet

import org.springframework.test.context.DynamicPropertyRegistry
import org.testcontainers.postgresql.PostgreSQLContainer

object PostgresTestContainer {
    private val container: PostgreSQLContainer =
        PostgreSQLContainer("postgres:18-alpine").apply {
            withDatabaseName("vibewallet_test")
            withUsername("vibewallet_migrator")
            withPassword("vibewallet_test_password")
            start()
        }

    fun registerProperties(registry: DynamicPropertyRegistry) {
        registry.add("spring.datasource.url", container::getJdbcUrl)
        registry.add("spring.datasource.username", container::getUsername)
        registry.add("spring.datasource.password", container::getPassword)
        registry.add("spring.flyway.user", container::getUsername)
        registry.add("spring.flyway.password", container::getPassword)
    }
}
