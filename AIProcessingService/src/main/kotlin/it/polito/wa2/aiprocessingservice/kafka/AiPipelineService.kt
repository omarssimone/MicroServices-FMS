package it.polito.wa2.aiprocessingservice.kafka

import it.polito.wa2.aiprocessingservice.clients.ServiceAccountTokenProvider
import it.polito.wa2.aiprocessingservice.service.AiProcessingService
import it.polito.wa2.aiprocessingservice.service.RagService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Service
import org.springframework.web.client.RestTemplate
import java.util.UUID

enum class AiProcessingStatus {
    PENDING,
    COMPLETED,
    FAILED
}

@Service
class AiPipelineService(
    private val restTemplate: RestTemplate,
    private val tokenProvider: ServiceAccountTokenProvider,
    @Value("\${file.service.url}")
    private val fileServiceUrl: String,
    private val aiProcessingService: AiProcessingService,
    private val ragService: RagService
) {

    private val logger = LoggerFactory.getLogger(AiPipelineService::class.java)

    fun process(event: FileUploadEventDTO) {
        val token = tokenProvider.getAccessToken()
        val headers = HttpHeaders().apply { setBearerAuth(token) }

        // Idempotency check
        if (isAlreadyProcessed(UUID.fromString(event.fileVersionId), headers)) {
            logger.info(
                "FileVersion {} already processed. Skipping AI pipeline.",
                event.fileVersionId
            )
            return
        }

        logger.info("Starting AI pipeline for fileVersionId={}", event.fileVersionId)

        val contentText = downloadFileContent(event.fileVersionId, headers)

        val aiMetadata = aiProcessingService.generateMetadata(contentText)

        saveMetadata(event.fileVersionId, aiMetadata, headers)

        // RAG / embeddings are optional and must not break the pipeline
        try {
            ragService.storeDocumentEmbeddings(
                fileVersionId = event.fileVersionId,
                fileId = event.fileId,
                ownerUserId = event.ownerUserId,
                filename = event.filename,
                contentType = event.contentType,
                sensitivity = aiMetadata.sensitivity,
                content = contentText
            )
            logger.info(
                "Embeddings successfully generated for fileVersionId={}",
                event.fileVersionId
            )
        } catch (embeddingError: Exception) {
            logger.error(
                "Error while generating embeddings for fileVersionId={}",
                event.fileVersionId,
                embeddingError
            )
        }
    }

    private fun downloadFileContent(
        fileVersionId: String,
        headers: HttpHeaders
    ): String {
        val downloadUri =
            "$fileServiceUrl/api/v1/files/$fileVersionId/download"

        val entity = HttpEntity<Void>(headers)

        val response = restTemplate.exchange(
            downloadUri,
            HttpMethod.GET,
            entity,
            ByteArray::class.java
        )

        val contentBytes =
            response.body ?: throw RuntimeException("Downloaded file is empty")

        logger.info("File content downloaded for fileVersionId={}", fileVersionId)

        return String(contentBytes, Charsets.UTF_8)
    }

    private fun saveMetadata(
        fileVersionId: String,
        aiMetadata: Any,
        headers: HttpHeaders
    ) {
        val metadataUri =
            "$fileServiceUrl/api/v1/files/$fileVersionId/ai-metadata"

        val request = HttpEntity(aiMetadata, headers)

        restTemplate.postForEntity(
            metadataUri,
            request,
            Void::class.java
        )

        logger.info("AI metadata saved for fileVersionId={}", fileVersionId)
    }

    private fun isAlreadyProcessed(
        fileVersionId: UUID,
        headers: HttpHeaders
    ): Boolean {
        val statusUri =
            "$fileServiceUrl/api/v1/files/$fileVersionId/ai-status"

        return try {
            val entity = HttpEntity<Void>(headers)
            val response = restTemplate.exchange(
                statusUri,
                HttpMethod.GET,
                entity,
                AiProcessingStatus::class.java
            )
            response.body == AiProcessingStatus.COMPLETED
        } catch (ex: Exception) {
            // If the status cannot be retrieved, we prefer processing
            false
        }
    }
}
