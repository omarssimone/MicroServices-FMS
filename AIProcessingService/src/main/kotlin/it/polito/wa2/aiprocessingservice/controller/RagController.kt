package it.polito.wa2.aiprocessingservice.controller

import it.polito.wa2.aiprocessingservice.dto.DocumentQueryRequest
import it.polito.wa2.aiprocessingservice.dto.DocumentQueryResponse
import it.polito.wa2.aiprocessingservice.service.RagService
import org.slf4j.LoggerFactory
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*

/**
 * RAG Controller with Keycloak JWT-based authorization
 *
 * SECURITY: ownerUserId is provided by FileService (which extracted it from user's JWT)
 * FileService authenticates using client credentials (service account)
 */
@RestController
@RequestMapping("/api/v1/rag")
class RagController(
    private val ragService: RagService
) {
    private val logger = LoggerFactory.getLogger(RagController::class.java)

    @PostMapping("/query")
    fun queryDocuments(@RequestBody request: DocumentQueryRequest): ResponseEntity<DocumentQueryResponse> {
        logger.info("RAG query received - ownerUserId=${request.ownerUserId}, accessibleFiles=${request.accessibleFileIds.size}, question='${request.question}'")

        val response = ragService.queryDocuments(
            question = request.question,
            ownerUserId = request.ownerUserId,
            accessibleFileIds = request.accessibleFileIds,
            sensitivity = request.sensitivity,
            topK = request.topK
        )

        return ResponseEntity.ok(response)
    }
}

