package it.polito.wa2.aiprocessingservice.service

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import org.slf4j.LoggerFactory
import org.springframework.ai.chat.client.ChatClient
import org.springframework.stereotype.Service

/**
 * Service for AI file elaboration
 */
@Service
class AiProcessingService(
    private val chatClient: ChatClient
) {
    private val logger = LoggerFactory.getLogger(AiProcessingService::class.java)
    private val mapper = jacksonObjectMapper()

    private fun chat(prompt: String): String =
        chatClient.prompt().user(prompt).call().content() ?: ""

    // generate a summary of the file
    fun generateSummary(content: String): String {
        val prompt = "You are a helpful assistant that creates concise summaries. Summarize: $content"
        return chat(prompt).ifBlank { "Unable to generate summary" }
    }

    // extract relevant tags from the file
    fun extractTags(content: String): List<String> {
        val prompt = "You are a helpful assistant that extracts relevant tags from text. Return only tags separated by commas. Text: $content"
        return chat(prompt)
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    //classify sensitivity level of the document
    fun classifySensitivity(content: String): String {
        val prompt = "You are a document classifier. Classify the sensitivity level as: PUBLIC, INTERNAL, CONFIDENTIAL, or RESTRICTED. Text: $content"
        return chat(prompt).ifBlank { "INTERNAL" }
    }

    // generate all metadata
    fun generateMetadata(content: String): AiMetadata {
        val prompt = """
            Analyze the following document and provide:
            1. A brief summary (max 200 words)
            2. Relevant tags (comma-separated)
            3. Sensitivity classification (PUBLIC, INTERNAL, CONFIDENTIAL, or RESTRICTED)
            
            Return ONLY a valid JSON object with keys: summary (string), tags (array), sensitivity (string)
            Document:
            $content
        """.trimIndent()

        val raw = chat(prompt)
        logger.info("AI raw response: ${raw.take(200)}")
        val cleaned = raw
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```")
            .trim()
        return try {
            mapper.readValue(cleaned)
        } catch (e: Exception) {
            logger.warn("Failed to parse AI JSON, returning fallback", e)
            AiMetadata(
                summary = generateSummary(content),
                tags = extractTags(content),
                sensitivity = classifySensitivity(content)
            )
        }
    }
}

// data class for AImetadata
data class AiMetadata(
    val summary: String,
    val tags: List<String>,
    val sensitivity: String
)
