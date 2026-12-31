package com.vibewallet.api

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import org.springframework.boot.health.actuate.endpoint.CompositeHealthDescriptor
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint
import org.springframework.boot.health.actuate.endpoint.IndicatedHealthDescriptor
import org.springframework.boot.health.contributor.Status
import org.springframework.http.HttpStatus

class HealthControllerTest {
    @Test
    fun `returns 200 UP when overall and db statuses are UP using a single health call`() {
        val healthEndpoint = mock(HealthEndpoint::class.java)
        val dbDescriptor = mock(CompositeHealthDescriptor::class.java)
        val compositeDescriptor = mock(CompositeHealthDescriptor::class.java)

        `when`(dbDescriptor.status).thenReturn(Status.UP)
        `when`(compositeDescriptor.status).thenReturn(Status.UP)
        `when`(compositeDescriptor.components).thenReturn(mapOf("db" to dbDescriptor))
        `when`(healthEndpoint.health()).thenReturn(compositeDescriptor)

        val response = HealthController(healthEndpoint).checkHealth()

        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        assertThat(response.body).isEqualTo(SystemHealthResponse(status = "UP", database = "UP"))
        verify(healthEndpoint, times(1)).health()
        verifyNoMoreInteractions(healthEndpoint)
    }

    @Test
    fun `returns 503 when db component is missing even if overall status is UP`() {
        val healthEndpoint = mock(HealthEndpoint::class.java)
        val compositeDescriptor = mock(CompositeHealthDescriptor::class.java)

        `when`(compositeDescriptor.status).thenReturn(Status.UP)
        `when`(compositeDescriptor.components).thenReturn(emptyMap())
        `when`(healthEndpoint.health()).thenReturn(compositeDescriptor)

        val response = HealthController(healthEndpoint).checkHealth()

        assertThat(response.statusCode).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
        assertThat(response.body).isEqualTo(SystemHealthResponse(status = "DOWN", database = "UNKNOWN"))
        verify(healthEndpoint, times(1)).health()
        verifyNoMoreInteractions(healthEndpoint)
    }

    @Test
    fun `returns 503 when overall status is DOWN even if db component is UP`() {
        val healthEndpoint = mock(HealthEndpoint::class.java)
        val dbDescriptor = mock(CompositeHealthDescriptor::class.java)
        val compositeDescriptor = mock(CompositeHealthDescriptor::class.java)

        `when`(dbDescriptor.status).thenReturn(Status.UP)
        `when`(compositeDescriptor.status).thenReturn(Status.DOWN)
        `when`(compositeDescriptor.components).thenReturn(mapOf("db" to dbDescriptor))
        `when`(healthEndpoint.health()).thenReturn(compositeDescriptor)

        val response = HealthController(healthEndpoint).checkHealth()

        assertThat(response.statusCode).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
        assertThat(response.body).isEqualTo(SystemHealthResponse(status = "DOWN", database = "UP"))
        verify(healthEndpoint, times(1)).health()
        verifyNoMoreInteractions(healthEndpoint)
    }

    @Test
    fun `returns 503 when health descriptor is not composite`() {
        val healthEndpoint = mock(HealthEndpoint::class.java)
        val nonCompositeDescriptor = mock(IndicatedHealthDescriptor::class.java)
        `when`(nonCompositeDescriptor.status).thenReturn(Status.UP)
        `when`(healthEndpoint.health()).thenReturn(nonCompositeDescriptor)

        val response = HealthController(healthEndpoint).checkHealth()

        assertThat(response.statusCode).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
        assertThat(response.body).isEqualTo(SystemHealthResponse(status = "DOWN", database = "UNKNOWN"))
        verify(healthEndpoint, times(1)).health()
        verifyNoMoreInteractions(healthEndpoint)
    }

    @Test
    fun `returns 503 when db component reports DOWN`() {
        val healthEndpoint = mock(HealthEndpoint::class.java)
        val dbDescriptor = mock(CompositeHealthDescriptor::class.java)
        val compositeDescriptor = mock(CompositeHealthDescriptor::class.java)

        `when`(dbDescriptor.status).thenReturn(Status.DOWN)
        `when`(compositeDescriptor.status).thenReturn(Status.DOWN)
        `when`(compositeDescriptor.components).thenReturn(mapOf("db" to dbDescriptor))
        `when`(healthEndpoint.health()).thenReturn(compositeDescriptor)

        val response = HealthController(healthEndpoint).checkHealth()

        assertThat(response.statusCode).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
        assertThat(response.body).isEqualTo(SystemHealthResponse(status = "DOWN", database = "DOWN"))
        verify(healthEndpoint, times(1)).health()
        verifyNoMoreInteractions(healthEndpoint)
    }
}
