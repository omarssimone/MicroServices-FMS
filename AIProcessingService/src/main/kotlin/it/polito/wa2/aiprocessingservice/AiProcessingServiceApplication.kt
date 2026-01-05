package it.polito.wa2.aiprocessingservice

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication(
    exclude = [
        // We use OpenAI (GROQ) only for CHAT
        org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration::class,
        // We use Ollama only for EMBEDDINGS
        org.springframework.ai.model.ollama.autoconfigure.OllamaChatAutoConfiguration::class
    ]
)
class AiProcessingServiceApplication

fun main(args: Array<String>) {
    runApplication<AiProcessingServiceApplication>(*args)
}
