package it.polito.wa2.aiprocessingservice.kafka

import io.mockk.*
import it.polito.wa2.aiprocessingservice.clients.ServiceAccountTokenProvider
import it.polito.wa2.aiprocessingservice.service.AiProcessingService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseEntity
import org.springframework.web.client.RestTemplate
import kotlin.test.assertEquals

class FileUploadListenerTest {

    private val restTemplate = mockk<RestTemplate>(relaxed = true)
    private val tokenProvider = mockk<ServiceAccountTokenProvider>()
    private val aiProcessingService = mockk<AiProcessingService>(relaxed = true)
    private lateinit var listener: FileUploadListener

    private val fileServiceUrl = "http://file-service"

    @BeforeEach
    fun setup() {
        clearMocks(restTemplate, tokenProvider, aiProcessingService)
        listener = FileUploadListener(restTemplate, tokenProvider, fileServiceUrl, aiProcessingService)
    }

    @Test
    fun `onFileUpload - successful download sends bearer token and calls correct uri`() {
        val event = FileUploadEventDTO(
            fileId = "f1",
            fileVersionId = "v1",
            filename = "file.txt",
            contentType = "text/plain",
            ownerUserId = "owner"
        )
        val expectedUri = "$fileServiceUrl/api/v1/files/${event.fileVersionId}/download"

        every { tokenProvider.getAccessToken() } returns "token123"
        val capturedEntity = slot<HttpEntity<*>>()
        every {
            restTemplate.exchange(
                expectedUri,
                HttpMethod.GET,
                capture(capturedEntity),
                ByteArray::class.java
            )
        } returns ResponseEntity.ok("hello".toByteArray())

        assertDoesNotThrow {
            listener.onFileUpload(event, "file-upload.completed", 10L)
        }

        verify(exactly = 1) { tokenProvider.getAccessToken() }
        verify(exactly = 1) {
            restTemplate.exchange(expectedUri, HttpMethod.GET, any(), ByteArray::class.java)
        }

        val authHeader = capturedEntity.captured.headers.getFirst(HttpHeaders.AUTHORIZATION)
        assertEquals("Bearer token123", authHeader)
    }

    @Test
    fun `onFileUpload - response body null is handled gracefully`() {
        val event = FileUploadEventDTO("f2", "v2", "file2.txt", "text/plain", "owner2")
        val expectedUri = "$fileServiceUrl/api/v1/files/${event.fileVersionId}/download"

        every { tokenProvider.getAccessToken() } returns "t"
        every {
            restTemplate.exchange(expectedUri, HttpMethod.GET, any(), ByteArray::class.java)
        } returns ResponseEntity.ok(null)

        assertDoesNotThrow {
            listener.onFileUpload(event, "file-upload.completed", 5L)
        }

        verify { tokenProvider.getAccessToken() }
        verify { restTemplate.exchange(expectedUri, HttpMethod.GET, any(), ByteArray::class.java) }
    }

    @Test
    fun `onFileUpload - restTemplate throws exception is caught`() {
        val event = FileUploadEventDTO("f3", "v3", "file3.txt", "text/plain", "owner3")
        val expectedUri = "$fileServiceUrl/api/v1/files/${event.fileVersionId}/download"

        every { tokenProvider.getAccessToken() } returns "t"
        every {
            restTemplate.exchange(expectedUri, HttpMethod.GET, any(), ByteArray::class.java)
        } throws RuntimeException("network")

        assertDoesNotThrow {
            listener.onFileUpload(event, "file-upload.completed", 0L)
        }

        verify { tokenProvider.getAccessToken() }
        verify { restTemplate.exchange(expectedUri, HttpMethod.GET, any(), ByteArray::class.java) }
    }
}