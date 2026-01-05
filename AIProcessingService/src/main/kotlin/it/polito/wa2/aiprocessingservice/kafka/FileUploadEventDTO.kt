package it.polito.wa2.aiprocessingservice.kafka

data class FileUploadEventDTO(
    val fileId: String,
    val fileVersionId: String,
    val filename: String,
    val contentType: String,
    val ownerUserId: String
)