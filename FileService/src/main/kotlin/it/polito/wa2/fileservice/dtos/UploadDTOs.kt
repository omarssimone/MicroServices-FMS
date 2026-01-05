package it.polito.wa2.fileservice.dtos

import it.polito.wa2.fileservice.entities.Upload
import java.time.Instant

data class UploadDTO(
    val id: String,
    val fileId: String?,              // se non null -> upload per una File esistente (nuova versione)
    val uploadLength: Long?,
    val currentOffset: Long,
    val checksum: String?,
    val completedAt: Instant?,
    val createdAt: Instant,
    val expiresAt: Instant,
    val status: String,
    val chunkCount: Int,
    val mergeMode: String?,
    val partSizes: List<Long>
)

fun Upload.toDTO() = UploadDTO(
    id = this.id,
    fileId = this.fileId,
    uploadLength = this.uploadLength,
    currentOffset = this.currentOffset,
    checksum = this.checksum,
    completedAt = this.completedAt,
    createdAt = this.createdAt,
    expiresAt = this.expiresAt,
    status = this.status.name,
    chunkCount = this.partSizes.size,
    mergeMode = this.mergeMode?.name,
    partSizes = this.partSizes.toList()
)
