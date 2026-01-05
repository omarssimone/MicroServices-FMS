package it.polito.wa2.fileservice.services

import it.polito.wa2.fileservice.entities.UploadStatus
import it.polito.wa2.fileservice.repository.UploadRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Instant

@Service
class UploadCleanUpService(
    private val uploadService: UploadService,
    private val uploadRepository: UploadRepository,
    private val storageService: StorageService,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedRate = 60*60*1000)
    fun cleanupExpiredUploads() {
        logger.info("Running cleanup of expired uploads")

        val now = Instant.now()

        val expiredUploads = uploadRepository.findExpiredUploads(now)

        logger.info("${'$'}{expiredUploads.size} expired uploads")

        expiredUploads.forEach { upload ->
            logger.info("Cleaning up expired upload: ${'$'}{upload.id}")
            try {
                // capture mutable properties locally
                val objectKey = upload.objectKey
                val bucket = upload.bucket

                // Delete from storage if we have an objectKey
                if (!objectKey.isNullOrBlank()) {
                    storageService.deleteObject(bucket, objectKey)
                } else {
                    logger.info("No objectKey for upload ${'$'}{upload.id}, skipping storage delete")
                }

                // Update status to EXPIRED
                upload.status = UploadStatus.EXPIRED
                uploadRepository.save(upload)

                logger.info("Expired upload ${'$'}{upload.id} cleaned up successfully")
            } catch (e: Exception) {
                logger.error("Error cleaning up expired upload ${'$'}{upload.id}: ${'$'}{e.message}")
                upload.status = UploadStatus.FAILED
                uploadRepository.save(upload)
            }
        }
    }

    fun cleanupNow() = cleanupExpiredUploads()
}