package it.polito.wa2.aiprocessingservice

import io.mockk.MockKAnnotations
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.*
import it.polito.wa2.aiprocessingservice.clients.FileServiceClient
import it.polito.wa2.aiprocessingservice.clients.ServiceAccountTokenProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.client.RestTemplate

@ExtendWith(MockKExtension::class)
class FileServiceClientTest {

    @MockK
    lateinit var restTemplate: RestTemplate

    @MockK
    lateinit var tokenProvider: ServiceAccountTokenProvider

    lateinit var client: FileServiceClient

    @BeforeEach
    fun setUp() {
        MockKAnnotations.init(this)
        client = FileServiceClient(restTemplate, tokenProvider, "http://fileservice")
    }

    @Test
    fun `calls fileservice with authorization when token present`() {
        every { tokenProvider.getAccessToken() } returns "tok123"

        val responseEntity: ResponseEntity<Map<*, *>> =
            ResponseEntity(mapOf("id" to "123") as Map<*, *>, HttpStatus.OK)
        val slot = slot<HttpEntity<*>>()

        every {
            restTemplate.exchange(
                eq("http://fileservice/files/123"),
                eq(HttpMethod.GET),
                capture(slot),
                eq(Map::class.java)
            )
        } returns responseEntity

        val result = client.fetchFileMetadata("123")

        assertEquals("123", result["id"])
        val authHeader = slot.captured.headers.getFirst(HttpHeaders.AUTHORIZATION)
        assertEquals("Bearer tok123", authHeader)

        verify { tokenProvider.getAccessToken() }
        verify { restTemplate.exchange(any<String>(), any<HttpMethod>(), any<HttpEntity<*>>(), any<Class<*>>()) }
        confirmVerified(restTemplate, tokenProvider)
    }

    @Test
    fun `throws when token missing and does not call resttemplate`() {
        every { tokenProvider.getAccessToken() } returns ""

        assertThrows(IllegalStateException::class.java) {
            client.fetchFileMetadata("123")
        }

        verify { tokenProvider.getAccessToken() }
        verify(exactly = 0) { restTemplate.exchange(any<String>(), any<HttpMethod>(), any<HttpEntity<*>>(), any<Class<*>>()) }
        confirmVerified(restTemplate, tokenProvider)
    }
}