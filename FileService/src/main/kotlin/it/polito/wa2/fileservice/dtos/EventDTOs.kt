package it.polito.wa2.fileservice.dtos

import java.util.UUID

data class FileUploadEventDTO(
    val fileVersionId: UUID,
    val fileId: UUID,
    val ownerUserId: UUID,
    val filename: String,
    val contentType: String
)