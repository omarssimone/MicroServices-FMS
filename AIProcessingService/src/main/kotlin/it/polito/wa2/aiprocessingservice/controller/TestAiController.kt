package it.polito.wa2.aiprocessingservice.controller

import it.polito.wa2.aiprocessingservice.service.AiProcessingService
import org.springframework.web.bind.annotation.*

/**
 * Controller di test per verificare l'integrazione AI (Groq/OpenAI compatibile).
 * Endpoint: http://localhost:8084/api/test
 */
@RestController
@RequestMapping("/api/test")
class TestAiController(
    private val aiProcessingService: AiProcessingService
) {

    /**
     * Test base: invia un messaggio e ricevi una risposta.
     * GET http://localhost:8084/api/test/chat?message=Hello
     */
    @GetMapping("/chat")
    fun testChat(@RequestParam message: String): Map<String, String> {
        val summary = aiProcessingService.generateSummary(message)
        return mapOf(
            "input" to message,
            "response" to summary
        )
    }

    /**
     * Test generazione riassunto.
     * POST http://localhost:8084/api/test/summary
     * Body: { "content": "testo da riassumere..." }
     */
    @PostMapping("/summary")
    fun testSummary(@RequestBody request: TestRequest): Map<String, String> {
        val summary = aiProcessingService.generateSummary(request.content)
        return mapOf(
            "summary" to summary
        )
    }

    /**
     * Test estrazione tag.
     * POST http://localhost:8084/api/test/tags
     * Body: { "content": "testo da analizzare..." }
     */
    @PostMapping("/tags")
    fun testTags(@RequestBody request: TestRequest): Map<String, List<String>> {
        val tags = aiProcessingService.extractTags(request.content)
        return mapOf(
            "tags" to tags
        )
    }

    /**
     * Test classificazione sensibilità.
     * POST http://localhost:8084/api/test/sensitivity
     * Body: { "content": "documento da classificare..." }
     */
    @PostMapping("/sensitivity")
    fun testSensitivity(@RequestBody request: TestRequest): Map<String, String> {
        val sensitivity = aiProcessingService.classifySensitivity(request.content)
        return mapOf(
            "sensitivity" to sensitivity
        )
    }

    /**
     * Test completo: genera tutti i metadati.
     * POST http://localhost:8084/api/test/metadata
     * Body: { "content": "documento da analizzare..." }
     */
    @PostMapping("/metadata")
    fun testMetadata(@RequestBody request: TestRequest): Map<String, Any> {
        val metadata = aiProcessingService.generateMetadata(request.content)
        return mapOf(
            "summary" to metadata.summary,
            "tags" to metadata.tags,
            "sensitivity" to metadata.sensitivity
        )
    }
}

data class TestRequest(
    val content: String
)
