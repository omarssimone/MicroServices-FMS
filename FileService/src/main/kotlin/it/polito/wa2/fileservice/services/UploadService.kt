package it.polito.wa2.fileservice.services

import com.fasterxml.jackson.databind.ObjectMapper
import it.polito.wa2.fileservice.entities.Upload
import it.polito.wa2.fileservice.entities.MergeMode
import it.polito.wa2.fileservice.entities.UploadStatus
import it.polito.wa2.fileservice.entities.File
import it.polito.wa2.fileservice.entities.FileVersion
import it.polito.wa2.fileservice.exception.*
import it.polito.wa2.fileservice.repository.UploadRepository
import it.polito.wa2.fileservice.repository.FileRepository
import it.polito.wa2.fileservice.repository.FileVersionRepository
import it.polito.wa2.fileservice.utils.SecurityUtils
import it.polito.wa2.fileservice.dtos.FileUploadEventDTO
import it.polito.wa2.fileservice.entities.FilesOutboxEvent
import it.polito.wa2.fileservice.repository.FilesOutboxRepository
import jakarta.transaction.Transactional
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.io.InputStream
import java.io.SequenceInputStream
import java.security.MessageDigest
import java.util.Collections
import java.time.Instant
import java.util.Base64
import java.util.UUID

@Service
class UploadService(
    private val uploadRepository: UploadRepository,
    private val storageService: StorageService,
    private val fileRepository: FileRepository,
    private val fileVersionRepository: FileVersionRepository,
    private val outboxRepository: FilesOutboxRepository,
    @Value("\${minio.bucket}") private val defaultBucket: String,
    private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(UploadService::class.java)

    private fun parseTusMetadata(header: String?): Map<String, String> {
        if (header.isNullOrBlank()) return emptyMap()

        // Diagnostic log: show raw header received (use DEBUG to avoid noisy logs in production)
        logger.debug("event=parse_tus_metadata_raw header={}", header)

        val map = header.split(",")
            .mapNotNull { it.split(" ").takeIf { parts -> parts.size == 2 } }
            .associate { (key, value) ->
                val normalizedKey = key.trim().lowercase()
                val decodedValue = try {
                    String(Base64.getDecoder().decode(value), Charsets.UTF_8)
                } catch (e: Exception) {
                    logger.warn("Failed to decode metadata value for key {}: {} (err={})", key, value, e.message)
                    ""
                }
                normalizedKey to decodedValue
            }

        // Diagnostic log: show parsed metadata map
        logger.debug("event=parse_tus_metadata_parsed map={}", map)

        return map
    }


    fun createUpload(uploadLength: Long?, metadataHeader: String?, checksumBase64: String? = null): Upload {
        val startTime = System.currentTimeMillis()
        val metadata = parseTusMetadata(metadataHeader)
        val filename = metadata["filename"]
        val contentType = metadata["contenttype"]

        // create a new Upload with defaults and assign properties explicitly to avoid named-arg resolution issues
        val upload = Upload()
        upload.filename = filename
        upload.uploadLength = uploadLength
        upload.contentType = contentType
        upload.status = UploadStatus.PENDING
        upload.bucket = defaultBucket
        upload.checksum = checksumBase64

        uploadRepository.save(upload)
        val duration = System.currentTimeMillis() - startTime
        logger.info(
            "event=upload_created uploadId={} filename={} uploadLength={} contentType={} durationMs={} checksum_provided= {}",
            upload.id, filename, uploadLength, contentType, duration, !checksumBase64.isNullOrBlank()
        )
        return upload
    }


    fun createUploadForFile(fileId: String, uploadLength: Long?, metadataHeader: String?, checksumBase64: String? = null): Upload {
        val file = fileRepository.findById(fileId).orElseThrow { FileNotFoundException("File with id $fileId not found") }

        val upload = createUpload(uploadLength, metadataHeader, checksumBase64)
        upload.fileId = file.id
        uploadRepository.save(upload)
        return upload
    }

    fun getUpload(uploadId: String): Upload? {
        return uploadRepository.findById(uploadId)
            .orElseThrow { UploadNotFoundException(uploadId) }
    }


    @Transactional
    fun patchUpload(uploadId: String, uploadOffsetHeader: Long, chunkStream: InputStream, chunkSize: Long): Long {
        val startTime = System.currentTimeMillis()
        val upload = uploadRepository.findById(uploadId).orElseThrow { UploadNotFoundException(uploadId) }

        if (upload.status == UploadStatus.COMPLETED)
            throw UploadAlreadyCompletedException(uploadId)

        if (upload.status == UploadStatus.DELETED)
            throw UploadGoneException(uploadId)

        val current = upload.currentOffset
        if (uploadOffsetHeader != current)
            throw UploadOffsetMismatchException(uploadId, current, uploadOffsetHeader)

        val partIndex = upload.nextPartIndex
        val partKey = "uploads/${upload.id}/parts/$partIndex"

        logger.info(
            "event=chunk_upload_start uploadId={} partIndex={} chunkSize={} currentOffset={} expectedFinalSize={}",
            upload.id, partIndex, chunkSize, current, upload.uploadLength
        )

        try {
            storageService.putObject(upload.bucket, partKey, chunkStream, chunkSize)

            upload.partSizes.add(chunkSize)
            upload.currentOffset = current + chunkSize
            upload.nextPartIndex = partIndex + 1
            upload.status = UploadStatus.UPLOADING
            uploadRepository.save(upload)

            val duration = System.currentTimeMillis() - startTime
            logger.info(
                "event=chunk_accepted uploadId={} partIndex={} chunkSize={} newOffset={} totalParts={} durationMs={}",
                upload.id, partIndex, chunkSize, upload.currentOffset, upload.nextPartIndex, duration
            )

            if (upload.uploadLength != null && upload.currentOffset == upload.uploadLength) {
                finalizeUpload(upload)
            }

        } catch (e: Exception) {
            upload.status = UploadStatus.FAILED
            uploadRepository.save(upload)
            val duration = System.currentTimeMillis() - startTime
            logger.error(
                "event=chunk_upload_failed uploadId={} partIndex={} error={} durationMs={}",
                upload.id, partIndex, e.message, duration
            )
            throw UploadStorageException("Failed to upload chunk at part $partIndex: ${e.message}", e)
        }

        return upload.currentOffset
    }

    @Transactional
    fun finalizeUpload(upload: Upload) {
        val startTime = System.currentTimeMillis()
        val partKeys = (0 until upload.nextPartIndex).map { "uploads/${upload.id}/parts/$it" }

        val isNewFile = upload.fileId == null
        val targetFileId = upload.fileId ?: UUID.randomUUID().toString()

        val finalKey = if (isNewFile) {
            "uploads/$targetFileId/v1/${upload.filename ?: upload.id}"
        } else {
            val file = fileRepository.findById(upload.fileId!!).orElseThrow { RuntimeException("File not found: ${upload.fileId}") }
            val nextVersion = (fileVersionRepository.findTopByFile_IdOrderByVersionNumberDesc(file.id)?.versionNumber ?: 0) + 1
            "uploads/$targetFileId/v$nextVersion/${upload.filename ?: upload.id}"
        }

        val minComposeSize = 5 * 1024 * 1024 // 5MB

        logger.info(
            "event=compose_start uploadId={} objectKey={} totalParts={} totalSize={} partsData={}",
            upload.id, finalKey, partKeys.size, upload.uploadLength, upload.partSizes.joinToString(",")
        )

        try {
            if (upload.uploadLength != null && upload.uploadLength!! < minComposeSize && partKeys.isNotEmpty()) {
                logger.warn("event=compose_skipped_small_file uploadId={} size={} minComposeSize={}. Using manual merge.",
                    upload.id, upload.uploadLength, minComposeSize)

                val streams = partKeys.map { storageService.getObject(upload.bucket, it) }
                val combinedStream = SequenceInputStream(Collections.enumeration(streams))
                storageService.putObject(upload.bucket, finalKey, combinedStream, upload.uploadLength!!)
                upload.mergeMode = MergeMode.CLIENT_SIDE

            } else if (partKeys.isNotEmpty()) {
                var useManualMerge = false
                for (i in 0 until partKeys.size - 1) {
                    val size = storageService.getObjectSize(upload.bucket, partKeys[i])
                    if (size == null || size < minComposeSize) {
                        useManualMerge = true
                        break
                    }
                }

                if (useManualMerge) {
                    val streams = partKeys.map { storageService.getObject(upload.bucket, it) }
                    val combinedStream = SequenceInputStream(Collections.enumeration(streams))
                    val computedTotal = partKeys.mapNotNull { storageService.getObjectSize(upload.bucket, it) }.sum()
                    val totalSize = when {
                        upload.uploadLength != null -> upload.uploadLength
                        computedTotal > 0 -> computedTotal
                        else -> -1L
                    }!!
                    storageService.putObject(upload.bucket, finalKey, combinedStream, totalSize)
                    upload.mergeMode = MergeMode.CLIENT_SIDE
                } else {
                    storageService.composeObjects(upload.bucket, finalKey, partKeys)
                    upload.mergeMode = MergeMode.SERVER_SIDE
                }
            }

            // checksum
            val checksumStartTime = System.currentTimeMillis()
            val stream = storageService.getObject(upload.bucket, finalKey)
            val digest = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(8192)
            var read = stream.read(buf)
            while (read > 0) {
                digest.update(buf, 0, read)
                read = stream.read(buf)
            }
            stream.close()
            val calculatedChecksum = Base64.getEncoder().encodeToString(digest.digest())
            val checksumDuration = System.currentTimeMillis() - checksumStartTime

            if (!upload.checksum.isNullOrBlank() && upload.checksum != calculatedChecksum) {
                upload.status = UploadStatus.FAILED
                uploadRepository.save(upload)
                logger.error("event=checksum_mismatch uploadId={} objectKey={} expected={} actual={} durationMs={}",
                    upload.id, finalKey, upload.checksum, calculatedChecksum, checksumDuration)
                throw ChecksumMismatchException(upload.id, upload.checksum!!, calculatedChecksum)
            }

            // update upload object
            upload.objectKey = finalKey
            upload.finalChecksum = calculatedChecksum
            upload.status = UploadStatus.COMPLETED
            upload.completedAt = Instant.now()

            if (isNewFile) {
                // persist File first, then FileVersion, then update File.currentVersion
                val authenticatedUserId = SecurityUtils.getAuthenticatedUserId()
                logger.info("event=create_new_file uploadId={} fileId={} ownerId={}", upload.id, targetFileId, authenticatedUserId)
                val newFile = File(
                    id = targetFileId,
                    ownerId = authenticatedUserId,
                    createdAt = Instant.now()
                )
                val savedFile = fileRepository.save(newFile)
                fileRepository.flush()

                val version = FileVersion().apply {
                    file = savedFile
                    versionNumber = 1
                    // resolved filename used for the version
                    val resolvedFilename = upload.filename ?: "unnamed"
                    logger.info("event=create_version_filename uploadId={} resolvedFilename={}", upload.id, resolvedFilename)
                    filename = resolvedFilename
                    size = upload.uploadLength ?: 0
                    contentType = upload.contentType
                    checksum = calculatedChecksum
                    objectKey = finalKey
                    bucket = upload.bucket
                    uploadedAt = Instant.now()
                }
                val savedVersion = fileVersionRepository.save(version)

                try {
                    val resolvedContentType = savedVersion.contentType ?: upload.contentType
                    val ownerIdStr = savedFile.ownerId
                    if (ownerIdStr != null && resolvedContentType != null && resolvedContentType.startsWith("text/", ignoreCase = true)) {
                        val payload = objectMapper.writeValueAsString(
                            mapOf(
                                "fileVersionId" to UUID.fromString(savedVersion.id),
                                "fileId" to savedFile.id,
                                "ownerUserId" to ownerIdStr,
                                "filename" to (savedVersion.filename ?: upload.filename ?: "unnamed"),
                                "contentType" to resolvedContentType
                            )
                        )
                        outboxRepository.save(
                            FilesOutboxEvent(
                                aggregateType = "FileVersion",
                                aggregateId = UUID.fromString(savedVersion.id),
                                eventType = "FileUploadCompleted",
                                payload = payload
                            )
                        )
                        logger.info("event=file_upload_event_sent uploadId={} fileVersionId={} fileId={}", upload.id, savedVersion.id, savedFile.id)
                    }
                } catch (e: Exception) {
                    logger.error("event=file_upload_event_not_sent uploadId={} error={} stackTrace={}",
                        upload.id, e.message, e.stackTraceToString())
                }

                savedFile.versions.add(savedVersion)
                savedFile.currentVersion = savedVersion
                savedFile.latestFilename = savedVersion.filename
                savedFile.latestContentType = savedVersion.contentType
                savedFile.latestChecksum = savedVersion.checksum
                savedFile.updatedAt = Instant.now()
                savedFile.latestSize = savedVersion.size
                fileRepository.save(savedFile)

                upload.fileId = savedFile.id
                uploadRepository.save(upload)
            } else {
                val existingfile = fileRepository.findById(upload.fileId!!).orElseThrow { RuntimeException("File not found: ${upload.fileId}") }
                val nextVersionNumber = (fileVersionRepository.findTopByFile_IdOrderByVersionNumberDesc(existingfile.id)?.versionNumber ?: 0) + 1

                val version = FileVersion().apply {
                    file = existingfile
                    versionNumber = nextVersionNumber
                    // resolved filename for version
                    val resolvedFilename = upload.filename ?: "unnamed"
                    logger.info("event=create_version_filename uploadId={} resolvedFilename={}", upload.id, resolvedFilename)
                    filename = resolvedFilename
                    size = upload.uploadLength ?: 0
                    contentType = upload.contentType
                    checksum = calculatedChecksum
                    objectKey = finalKey
                    bucket = upload.bucket
                    uploadedAt = Instant.now()
                }
                val savedVersion = fileVersionRepository.save(version)

                // Send Kafka event for updated file version if content type matches
                try {
                    val resolvedContentType = savedVersion.contentType ?: upload.contentType
                    val ownerIdStr = existingfile.ownerId
                    if (ownerIdStr != null && resolvedContentType != null && resolvedContentType.startsWith("text/", ignoreCase = true)) {
                        val payload = objectMapper.writeValueAsString(
                            mapOf(
                                "fileVersionId" to UUID.fromString(savedVersion.id),
                                "fileId" to existingfile.id,
                                "ownerUserId" to ownerIdStr,
                                "filename" to (savedVersion.filename ?: upload.filename ?: "unnamed"),
                                "contentType" to resolvedContentType
                            )
                        )
                        outboxRepository.save(
                            FilesOutboxEvent(
                                aggregateType = "FileVersion",
                                aggregateId = UUID.fromString(savedVersion.id),
                                eventType = "FileUploadCompleted",
                                payload = payload
                            )
                        )
                        logger.info("event=file_upload_event_sent uploadId={} fileVersionId={} fileId={}", upload.id, savedVersion.id, existingfile.id)
                    }
                } catch (e: Exception) {
                    logger.warn("event=file_upload_event_failed uploadId={} error={}", upload.id, e.message)
                }

                existingfile.currentVersion = savedVersion
                existingfile.latestFilename = savedVersion.filename
                existingfile.latestContentType = savedVersion.contentType
                existingfile.latestChecksum = savedVersion.checksum
                existingfile.updatedAt = Instant.now()
                existingfile.latestSize = savedVersion.size
                fileRepository.save(existingfile)
            }

            uploadRepository.save(upload)
            storageService.deleteObjects(upload.bucket, partKeys)

            val totalDuration = System.currentTimeMillis() - startTime
            logger.info(
                "event=upload_completed uploadId={} objectKey={} finalSize={} checksum={} mergeMode={} totalParts={} checksumDurationMs={} totalDurationMs={} checksumVerified={}",
                upload.id, finalKey, upload.uploadLength, calculatedChecksum, upload.mergeMode,
                partKeys.size, checksumDuration, totalDuration, upload.checksum != null
            )


        } catch (e: Exception) {
            upload.status = UploadStatus.FAILED
            uploadRepository.save(upload)
            val duration = System.currentTimeMillis() - startTime
            logger.error("event=compose_failed uploadId={} objectKey={} error={} durationMs={}", upload.id, finalKey, e.message, duration)
            throw UploadStorageException("Failed to finalize upload: ${e.message}", e)
        }
    }

    @Transactional
    fun deleteUpload(uploadId: String) {
        val startTime = System.currentTimeMillis()
        val upload = uploadRepository.findById(uploadId).orElseThrow { UploadNotFoundException(uploadId) }
        logger.info("event=upload_delete_start uploadId={} status={} objectKey={}", upload.id, upload.status, upload.objectKey)
        try {
            val bucket = upload.bucket
            val partPrefix = "uploads/${upload.id}/parts/"
            val finalPrefix = "uploads/${upload.id}/final/"

            val partKeys = storageService.listObjects(bucket, partPrefix)
            if (partKeys.isNotEmpty()) {
                storageService.deleteObjects(bucket, partKeys)
                logger.info("event=upload_delete_parts uploadId={} count={} totalSize={}", upload.id, partKeys.size, upload.partSizes.sum())
            }
            val finalKeys = storageService.listObjects(bucket, finalPrefix)
            if (finalKeys.isNotEmpty()) {
                storageService.deleteObjects(bucket, finalKeys)
                logger.info("event=upload_delete_final uploadId={} count={}", upload.id, finalKeys.size)
            }
            upload.status = UploadStatus.DELETED
            uploadRepository.save(upload)
            val duration = System.currentTimeMillis() - startTime
            logger.info(
                "event=upload_deleted uploadId={} durationMs={} partsCleaned={} finalsCleaned={}",
                upload.id, duration, partKeys.size, finalKeys.size
            )
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - startTime
            logger.error("event=upload_delete_failed uploadId={} error={} durationMs={}", uploadId, e.message, duration)
            throw UploadStorageException("Failed to delete upload: ${e.message}", e)
        }
    }

    fun verifyChunkChecksum(chunk: ByteArray, expectedBase64: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(chunk)
        val actualBase64 = Base64.getEncoder().encodeToString(digest.digest())
        return actualBase64 == expectedBase64
    }
}
