package it.polito.wa2.aiprocessingservice.config

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler

@ControllerAdvice
class GlobalExceptionHandler {

    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<Map<String, Any>> {
        logger.error("Unhandled exception: ${e.message}", e)

        val errorMessage = when {
            e.message?.contains("Connection refused") == true ->
                "Service dependency unavailable. Please ensure Ollama and PostgreSQL are running."
            e.message?.contains("Ollama") == true || e.message?.contains("embedding") == true ->
                "Embedding service unavailable. Please ensure Ollama is running with nomic-embed-text model."
            e.message?.contains("GROQ") == true || e.message?.contains("chat") == true ->
                "AI chat service unavailable. Please check GROQ API key configuration."
            e.message?.contains("vector") == true || e.message?.contains("pgvector") == true ->
                "Vector database unavailable. Please ensure PostgreSQL with pgvector is running."
            else -> "An internal error occurred: ${e.message}"
        }

        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(mapOf(
                "error" to errorMessage,
                "details" to (e.message ?: "Unknown error"),
                "type" to e.javaClass.simpleName
            ))
    }
}

