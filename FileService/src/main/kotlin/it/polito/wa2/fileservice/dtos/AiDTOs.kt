package it.polito.wa2.fileservice.dtos

/**
 * Request to set AI-generated metadata (Step 6)
 */
data class SetAiMetadataRequest(
    val summary: String,
    val tags: List<String>,
    val sensitivity: String
)

/**
 * Request for RAG query (Step 7)
 * Note: ownerUserId and accessibleFileIds are extracted from JWT and permissions,
 * NOT from user request (for security)
 */
data class DocumentQueryRequest(
    val question: String,
    val sensitivity: String? = null,
    val topK: Int = 5
)

/**
 * Response from RAG query (Step 7)
 */
data class DocumentQueryResponse(
    val answer: String,
    val sources: List<DocumentSource>
)

/**
 * Document source used in RAG response (Step 7)
 */
data class DocumentSource(
    val fileVersionId: String,
    val filename: String,
    val chunkContent: String,
    val similarity: Double
)

