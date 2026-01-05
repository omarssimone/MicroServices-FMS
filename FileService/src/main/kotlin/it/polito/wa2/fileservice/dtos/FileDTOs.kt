package it.polito.wa2.fileservice.dtos

import it.polito.wa2.fileservice.entities.File
import it.polito.wa2.fileservice.entities.FileVersion
import java.time.Instant

data class FileSummaryDTO(
    val id: String,
    val filename: String?,
    val contentType: String?,
    val size: Long?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val status: String = "COMPLETED",
    val ownerId: String?,
    val ownerName: String? = null,
    val isOwner: Boolean = false,
    val isShared: Boolean = false
)

data class FileDetailDTO(
    val id: String,
    val filename: String?,
    val contentType: String?,
    val size: Long?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val ownerId: String?,
    val sharingRulesJson: String?,
    val versions: List<FileVersionDTO>
)

data class FileVersionDTO(
    val id: String,
    val versionNumber: Int,
    val filename: String?,
    val contentType: String?,
    val size: Long,
    val uploadDate: Instant,
    // AI Metadata fields
    val summary: String? = null,
    val tags: List<String> = emptyList(),
    val sensitivity: String? = null,
    val aiProcessingStatus: String = "PENDING" // PENDING, COMPLETED, FAILED
)

data class PagedFileResponse(
    val content: List<FileSummaryDTO>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int
)

data class UpdateFileRequest(
    val filename: String?
)

// Mapper per la lista (Summary)
fun File.toSummaryDTO(currentUserId: String? = null, ownerName: String? = null): FileSummaryDTO {
    val latest = this.versions.lastOrNull()
    val isOwner = currentUserId != null && this.ownerId == currentUserId
    val isShared = currentUserId != null && !isOwner && this.shares.any { it.sharedWithUserId == currentUserId }

    return FileSummaryDTO(
        id = this.id,
        filename = this.latestFilename ?: latest?.filename ?: "unknown",
        contentType = this.latestContentType ?: latest?.contentType ?: "application/octet-stream",
        size = latest?.size ?: 0L,
        createdAt = this.createdAt,
        updatedAt = this.updatedAt,
        ownerId = this.ownerId,
        ownerName = ownerName,
        isOwner = isOwner,
        isShared = isShared
    )
}

// Mapper per il dettaglio (Detail)
fun File.toDetailDTO(): FileDetailDTO {
    val latest = this.versions.lastOrNull()
    return FileDetailDTO(
        id = this.id,
        filename = this.latestFilename ?: latest?.filename ?: "unknown",
        contentType = this.latestContentType ?: latest?.contentType ?: "application/octet-stream",
        size = latest?.size ?: 0L,
        createdAt = this.createdAt,
        updatedAt = this.updatedAt,
        ownerId = this.ownerId,
        sharingRulesJson = this.sharingRulesJson,
        versions = this.versions.sortedByDescending { it.versionNumber }.map { it.toDTO() }
    )
}

// Mapper per la versione
fun FileVersion.toDTO() = FileVersionDTO(
    id = this.id,
    versionNumber = this.versionNumber,
    filename = this.filename,
    contentType = this.contentType,
    size = this.size,
    uploadDate = this.uploadedAt,
    summary = this.summary,
    tags = this.tags.toList(),
    sensitivity = this.sensitivity,
    aiProcessingStatus = if (this.summary != null) "COMPLETED" else "PENDING"
)
