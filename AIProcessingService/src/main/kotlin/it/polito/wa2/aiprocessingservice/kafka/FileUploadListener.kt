package it.polito.wa2.aiprocessingservice.kafka

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.support.KafkaHeaders
import org.springframework.messaging.handler.annotation.Header
import org.springframework.messaging.handler.annotation.Payload
import org.springframework.stereotype.Component

@Component
class FileUploadListener(
    private val aiPipelineService: AiPipelineService,
    private val objectMapper: ObjectMapper
) {

    private val logger = LoggerFactory.getLogger(FileUploadListener::class.java)

    @KafkaListener(
        topics = ["file-upload.completed", "file-upload.completed.public.files_outbox_events"],
        containerFactory = "kafkaListenerContainerFactory"
    )
    fun onFileUpload(
        @Payload message: String,
        @Header(KafkaHeaders.RECEIVED_TOPIC) topic: String,
        @Header(KafkaHeaders.OFFSET) offset: Long
    ) {
        logger.info("Received Kafka message on topic={}, offset={}", topic, offset)
        logger.debug("Raw message: {}", message)

        try {
            // Try to parse the message - it could be either:
            // 1. Direct FileUploadEventDTO (from direct Kafka producer)
            // 2. Debezium outbox format with payload field containing the event
            val event = parseMessage(message)

            if (event == null) {
                logger.warn("Could not parse message as FileUploadEventDTO")
                return
            }

            logger.info(
                "Parsed event: fileVersionId={}, filename={}, contentType={}",
                event.fileVersionId,
                event.filename,
                event.contentType
            )

            // Skip non-text files
            if (!event.contentType.startsWith("text/")) {
                logger.info(
                    "Skipping non-text fileVersionId={} with contentType={}",
                    event.fileVersionId,
                    event.contentType
                )
                return
            }

            aiPipelineService.process(event)

        } catch (ex: Exception) {
            logger.error("Error processing Kafka message: {}", ex.message, ex)
        }
    }

    private fun parseMessage(message: String): FileUploadEventDTO? {
        return try {
            // First, try to parse as Debezium outbox format
            val jsonNode = objectMapper.readTree(message)

            // Check if it's Debezium format (has payload field as string)
            if (jsonNode.has("payload") && jsonNode.get("payload").isTextual) {
                val payloadStr = jsonNode.get("payload").asText()
                objectMapper.readValue(payloadStr, FileUploadEventDTO::class.java)
            }
            // Check if payload is an object (nested JSON)
            else if (jsonNode.has("payload") && jsonNode.get("payload").isObject) {
                objectMapper.treeToValue(jsonNode.get("payload"), FileUploadEventDTO::class.java)
            }
            // Otherwise, try to parse as direct FileUploadEventDTO
            else {
                objectMapper.readValue(message, FileUploadEventDTO::class.java)
            }
        } catch (e: Exception) {
            logger.error("Failed to parse message: {}", e.message)
            null
        }
    }
}
