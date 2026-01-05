package it.polito.wa2.fileservice.clients

import it.polito.wa2.fileservice.dtos.DocumentQueryRequest
import it.polito.wa2.fileservice.dtos.DocumentQueryResponse
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import org.springframework.web.client.RestTemplate

/**
 * Client for calling AIProcessingService RAG endpoint
 *
 * Security: Uses client credentials flow (service account) like UserServiceClient
 */
@Component
class AiProcessingServiceClient(
    private val restTemplate: RestTemplate,
    private val serviceAccountTokenProvider: ServiceAccountTokenProvider,
    @Value("\${ai.processing.service.url:http://localhost:8084}") private val aiServiceUrl: String
) {
    private val logger = LoggerFactory.getLogger(AiProcessingServiceClient::class.java)

    private fun getHeaders(): HttpHeaders {
        val token = serviceAccountTokenProvider.getAccessToken()
        return HttpHeaders().apply {
            setBearerAuth(token)
        }
    }

    /**
     * Query documents using RAG
     *
     * Note: Passes ownerUserId and accessibleFileIds for security filtering
     * AIProcessingService will return chunks only from files user has access to
     */
    fun queryDocuments(ownerUserId: String, accessibleFileIds: List<String>, request: DocumentQueryRequest): DocumentQueryResponse {
        logger.info("Calling AIProcessingService RAG: userId=$ownerUserId, accessibleFiles=${accessibleFileIds.size}, question='${request.question}'")

        return try {
            val url = "$aiServiceUrl/api/v1/rag/query"

            // Create request with ownerUserId and accessibleFileIds for filtering
            val requestWithContext = mapOf(
                "ownerUserId" to ownerUserId,
                "accessibleFileIds" to accessibleFileIds,
                "question" to request.question,
                "sensitivity" to request.sensitivity,
                "topK" to request.topK
            )

            val entity = HttpEntity(requestWithContext, getHeaders())
            val response = restTemplate.exchange(
                url,
                HttpMethod.POST,
                entity,
                DocumentQueryResponse::class.java
            )

            logger.info("RAG query successful: ${response.body?.sources?.size ?: 0} sources")
            response.body ?: DocumentQueryResponse(
                answer = "No response from AI service",
                sources = emptyList()
            )

        } catch (e: Exception) {
            logger.error("Failed to query AIProcessingService: ${e.message}", e)
            DocumentQueryResponse(
                answer = "Error querying documents: ${e.message}",
                sources = emptyList()
            )
        }
    }
}

