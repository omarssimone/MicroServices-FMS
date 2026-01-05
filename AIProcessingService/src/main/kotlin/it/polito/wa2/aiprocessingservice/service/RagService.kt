package it.polito.wa2.aiprocessingservice.service

import it.polito.wa2.aiprocessingservice.dto.DocumentQueryResponse
import it.polito.wa2.aiprocessingservice.dto.DocumentSource
import org.slf4j.LoggerFactory
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.document.Document
import org.springframework.ai.reader.TextReader
import org.springframework.ai.transformer.splitter.TokenTextSplitter
import org.springframework.ai.vectorstore.VectorStore
import org.springframework.core.io.ByteArrayResource
import org.springframework.stereotype.Service

/**
 * RAG Service with manual implementation
 *
 * Note: We use manual RAG loop instead of QuestionAnswerAdvisor because:
 * 1. Spring AI 1.1.2 has limited advisor support
 * 2. We need custom security filtering by ownerUserId
 */
@Service
class RagService(
    private val vectorStore: VectorStore,
    private val chatClient: ChatClient
) {
    private val logger = LoggerFactory.getLogger(RagService::class.java)
    private val textSplitter = TokenTextSplitter(800, 100, 5, 10000, true)

    fun storeDocumentEmbeddings(
        fileVersionId: String,
        fileId: String,
        ownerUserId: String,
        filename: String,
        contentType: String,
        sensitivity: String,
        content: String
    ) {
        logger.info("Storing embeddings for fileVersionId=$fileVersionId, filename=$filename")

        try {
            val resource = ByteArrayResource(content.toByteArray())
            val textReader = TextReader(resource)
            val documents = textReader.get()
            val chunks = textSplitter.split(documents)

            logger.info("Document split into ${chunks.size} chunks")

            // Add metadata to each chunk for security filtering
            chunks.forEachIndexed { index, chunk ->
                chunk.metadata["fileVersionId"] = fileVersionId
                chunk.metadata["fileId"] = fileId
                chunk.metadata["ownerUserId"] = ownerUserId  // CRITICAL for security!
                chunk.metadata["filename"] = filename
                chunk.metadata["contentType"] = contentType
                chunk.metadata["sensitivity"] = sensitivity
                chunk.metadata["chunkIndex"] = index.toString()
            }

            vectorStore.add(chunks)
            logger.info("Successfully stored ${chunks.size} chunks for fileVersionId=$fileVersionId")

        } catch (e: Exception) {
            logger.error("Failed to store embeddings: ${e.message}", e)
            throw e
        }
    }

    /**
     * Query documents using RAG with security filtering
     *
     * Security: Returns documents where fileId is in accessibleFileIds list
     * This includes both owned files AND shared files (editor/viewer permissions)
     */
    fun queryDocuments(
        question: String,
        ownerUserId: String,
        accessibleFileIds: List<String>,
        sensitivity: String?,
        topK: Int = 5
    ): DocumentQueryResponse {
        logger.info("RAG query: question='$question', ownerUserId=$ownerUserId, accessibleFiles=${accessibleFileIds.size}, topK=$topK")

        // Check if there are accessible files
        if (accessibleFileIds.isEmpty()) {
            logger.warn("No accessible files for user $ownerUserId")
            return DocumentQueryResponse(
                answer = "You don't have access to any documents yet. Please upload some files first.",
                sources = emptyList()
            )
        }

        try {
            // Retrieve more documents than needed to allow for filtering
            // Note: Using basic similarity search - topK filtering done in post-processing
            logger.info("Performing similarity search...")
            val similarDocuments: List<Document> = try {
                vectorStore.similaritySearch(question)
            } catch (e: Exception) {
                logger.error("VectorStore similarity search failed: ${e.message}", e)
                return DocumentQueryResponse(
                    answer = "Search service is temporarily unavailable. Please ensure Ollama is running with the nomic-embed-text model.",
                    sources = emptyList()
                )
            }

            logger.info("Found ${similarDocuments.size} similar documents before filtering")

            // If no documents in vector store at all
            if (similarDocuments.isEmpty()) {
                logger.info("No documents found in vector store")
                return DocumentQueryResponse(
                    answer = "No documents have been indexed yet. Please upload and wait for AI processing to complete.",
                    sources = emptyList()
                )
            }

            // SECURITY FILTER: Only allow documents from accessible files
            // User can access: files they own OR files shared with them
            val filteredDocuments = similarDocuments.filter { doc ->
                val docFileId = doc.metadata["fileId"] as? String
                val docSensitivity = doc.metadata["sensitivity"] as? String

                // Check file access (CRITICAL for authorization!)
                // File must be in the list of accessible files
                val hasAccess = docFileId != null && accessibleFileIds.contains(docFileId)

                // Check sensitivity if specified
                val sensitivityMatch = sensitivity == null || docSensitivity == sensitivity

                hasAccess && sensitivityMatch
            }.take(topK)

            if (filteredDocuments.isEmpty()) {
                logger.warn("No relevant documents found for ownerUserId=$ownerUserId with access to ${accessibleFileIds.size} files")
                return DocumentQueryResponse(
                    answer = "No relevant documents found to answer your question.",
                    sources = emptyList()
                )
            }

            logger.info("Found ${filteredDocuments.size} similar chunks after security filtering")

            // Build context from filtered documents
            val context = filteredDocuments.joinToString("\n\n") { doc: Document ->
                "Document: ${doc.metadata["filename"]}\n${doc.text ?: ""}"
            }

            // Create RAG prompt with retrieved context
            val ragPrompt = """
                You are an AI assistant that answers questions based ONLY on the information provided in the documents.
                
                Reference documents:
                $context
                
                User question: $question
                
                Instructions:
                1. Answer ONLY based on the information in the provided documents
                2. If the documents don't contain enough information, state it clearly
                3. Cite the document name when possible
                4. Be concise but complete
                
                Answer:
            """.trimIndent()

            // Generate answer using chat model (GROQ)
            val answer = try {
                chatClient.prompt()
                    .user(ragPrompt)
                    .call()
                    .content() ?: "Unable to generate an answer."
            } catch (e: Exception) {
                logger.error("Chat model failed: ${e.message}", e)
                "Unable to generate an answer. The AI service may be temporarily unavailable."
            }

            // Build sources list for transparency
            val sources = filteredDocuments.mapIndexed { index: Int, doc: Document ->
                val text = doc.text ?: ""
                DocumentSource(
                    fileVersionId = doc.metadata["fileVersionId"] as? String ?: "unknown",
                    filename = doc.metadata["filename"] as? String ?: "unknown",
                    chunkContent = text.take(200) + if (text.length > 200) "..." else "",
                    similarity = 1.0 - (index.toDouble() / topK)
                )
            }

            logger.info("Generated RAG answer with ${sources.size} sources")

            return DocumentQueryResponse(answer = answer, sources = sources)

        } catch (e: Exception) {
            logger.error("Failed to query documents: ${e.message}", e)
            throw e
        }
    }
}

