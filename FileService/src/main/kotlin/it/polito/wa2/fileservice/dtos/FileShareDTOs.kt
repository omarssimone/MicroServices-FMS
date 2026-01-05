package it.polito.wa2.fileservice.dtos

import it.polito.wa2.fileservice.entities.FileShare
import it.polito.wa2.fileservice.entities.SharePermission
import java.time.Instant

data class FileShareDTO(
    val id: String,
    val fileId: String,
    val sharedWithUserId: String,
    val permission: SharePermission,
    val createdAt: Instant,
    val updatedAt: Instant
)

data class CreateShareRequest(
    val userId: String,
    val permission: SharePermission
)

data class SharedFileDTO(
    val shareId: String,
    val fileId: String,
    val filename: String?,
    val contentType: String?,
    val size: Long?,
    val permission: SharePermission,
    val sharedAt: Instant,
    val ownerId: String,
    val ownerName: String? = null,
    val isOwner: Boolean = false
)

fun FileShare.toDTO() = FileShareDTO(
    id = this.id,
    fileId = this.file?.id ?: "",
    sharedWithUserId = this.sharedWithUserId,
    permission = this.permission,
    createdAt = this.createdAt,
    updatedAt = this.updatedAt
)
