package it.polito.wa2.aiprocessingservice.clients

import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import org.springframework.web.client.RestTemplate

@Component
class FileServiceClient(
    private val restTemplate: RestTemplate,
    private val tokenProvider: ServiceAccountTokenProvider,
    private val baseUrl: String = "http://fileservice" // sovrascrivibile via DI nei test
) {

    fun fetchFileMetadata(fileId: String): Map<String, Any> {
        val token = try {
            tokenProvider.getAccessToken()
        } catch (e: Exception) {
            throw IllegalStateException("Unable to obtain service account token", e)
        }

        if (token.isBlank()) {
            throw IllegalStateException("No access token available")
        }

        val headers = HttpHeaders().apply { setBearerAuth(token) }
        val request = HttpEntity<Void>(headers)
        val url = "$baseUrl/files/$fileId"

        val response: ResponseEntity<Map<*, *>> =
            restTemplate.exchange(url, HttpMethod.GET, request, Map::class.java)

        @Suppress("UNCHECKED_CAST")
        return response.body as? Map<String, Any> ?: emptyMap()
    }
}