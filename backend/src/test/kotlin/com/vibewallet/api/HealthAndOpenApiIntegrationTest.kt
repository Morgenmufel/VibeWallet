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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HealthAndOpenApiIntegrationTest {
    @LocalServerPort
    private var port: Int = 0

    private val httpClient: HttpClient = HttpClient.newHttpClient()
    private val jsonMapper: JsonMapper = JsonMapper.builder().build()

    @Test
    fun `health endpoint reports UP against PostgreSQL 18`() {
        val request =
            HttpRequest
                .newBuilder()
                .uri(URI.create("http://localhost:$port/health"))
                .GET()
                .build()

        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())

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
                .GET()
                .build()

        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())

        assertThat(response.statusCode()).isEqualTo(200)
        val spec = jsonMapper.readTree(response.body())
        assertThat(spec.get("openapi").asString()).startsWith("3.1")
        assertThat(spec.get("info").get("title").asString()).isEqualTo("VibeWallet Core API")
        assertThat(spec.get("paths").has("/health")).isTrue()
    }

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun configureDataSource(registry: DynamicPropertyRegistry) {
            PostgresTestContainer.registerProperties(registry)
        }
    }
}
