package it.polito.wa2.aiprocessingservice.dto

/**
 * RAG Query Request
 *
 * Security: ownerUserId and accessibleFileIds are provided by FileService
 * FileService extracts these from user's JWT and file sharing permissions
 * This ensures users can only query documents they own OR have access to (shared)
 */
data class DocumentQueryRequest(
    val ownerUserId: String,
    val accessibleFileIds: List<String>,  // File IDs user has access to (owner + shared)
    val question: String,
    val sensitivity: String? = null,
    val topK: Int = 5
)

data class DocumentQueryResponse(
    val answer: String,
    val sources: List<DocumentSource>
)

data class DocumentSource(
    val fileVersionId: String,
    val filename: String,
    val chunkContent: String,
    val similarity: Double
)

