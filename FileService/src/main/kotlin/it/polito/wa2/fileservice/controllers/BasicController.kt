package it.polito.wa2.fileservice.controllers

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import it.polito.wa2.fileservice.entities.UploadStatus
import it.polito.wa2.fileservice.services.UploadService
import it.polito.wa2.fileservice.exception.*
import it.polito.wa2.fileservice.services.ChecksumService
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.servlet.support.ServletUriComponentsBuilder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Tag(name = "Basic Upload API", description = "Endpoints for handling TUS protocol uploads")
@RestController
@CrossOrigin
class BasicController(private val uploadService: UploadService, private val checksumService: ChecksumService) {

    companion object {
        const val TUS_VERSION = "1.0.0"
        private const val TUS_MAX_SIZE = 1073741824L // 1GB
    }

    private val logger = LoggerFactory.getLogger(javaClass)

    @Operation(summary = "OPTIONS /uploads", description = "Handles OPTIONS requests for TUS uploads")
    @ApiResponses(value = [ApiResponse(
        responseCode = "204",
        description = "No Content - Successful OPTIONS request",
    )])
    @RequestMapping(value = ["/uploads"], method = [RequestMethod.OPTIONS])
    fun optionsUploads(@RequestHeader headers: Map<String, String>): ResponseEntity<Void> {
        val startTime = System.currentTimeMillis()
        val responseHeaders = HttpHeaders().apply {
            add("Tus-Version", TUS_VERSION)
            add("Tus-Extension", "creation, termination, expiration, checksum")
            add("Tus-Checksum-Algorithm", "sha256")
            add("Tus-Max-Size", TUS_MAX_SIZE.toString())
            add("Vary", "Origin")
            add("Access-Control-Allow-Methods", "POST,HEAD,PATCH,OPTIONS,DELETE")
            add(
                "Access-Control-Allow-Headers",
                "Origin, X-Requested-With, Content-Type, Accept, Final-Length, Upload-Metadata, Upload-Length, Tus-Resumable, Upload-Offset, Upload-Expires, Upload-Checksum"
            )
            add(
                "Access-Control-Expose-Headers",
                "Tus-Version,Tus-Extension,Tus-Max-Size,Location,Upload-Offset,Upload-Length,Upload-Metadata,Upload-Expires, Tus-Checksum-Algorithm"
            )
        }
        val duration = System.currentTimeMillis() - startTime
        logger.info("event=options_request durationMs={}", duration)
        return ResponseEntity(responseHeaders, HttpStatus.NO_CONTENT)
    }

    @Operation(summary = "HEAD /uploads/{id}", description = "Retrieves the status of an upload")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "204",
            description = "No Content - Upload exists and status retrieved successfully"
        ),
        ApiResponse(
            responseCode = "410",
            description = "Gone - has been removed or is no longer available"
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - Upload with id ID not found"
        )
    ])
    @RequestMapping("/uploads/{id}", method = [RequestMethod.HEAD])
    fun headUpload(@PathVariable id: String): ResponseEntity<Void> {
        val startTime = System.currentTimeMillis()
        val upload = uploadService.getUpload(id)

        if (upload?.status == UploadStatus.DELETED || upload?.expiresAt?.isBefore(Instant.now()) == true) {
            val duration = System.currentTimeMillis() - startTime
            logger.warn(
                "event=head_upload_gone uploadId={} status={} durationMs={}",
                id, upload?.status, duration
            )
            throw UploadGoneException(id)
        }

        val responseHeaders = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", upload?.currentOffset.toString())
            upload?.uploadLength?.let { add("Upload-Length", it.toString()) }
        }
        val duration = System.currentTimeMillis() - startTime
        logger.info(
            "event=head_upload_success uploadId={} currentOffset={} uploadLength={} status={} durationMs={}",
            id, upload?.currentOffset, upload?.uploadLength, upload?.status, duration
        )
        return ResponseEntity(responseHeaders, HttpStatus.NO_CONTENT)
    }

    @Operation(summary = "POST /uploads", description = "Creates a new upload")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "201",
            description = "Created - Upload created successfully"
        ),
        ApiResponse(
            responseCode = "400",
            description = "Bad Request - Bad request for upload operation op"
        ),
        ApiResponse(
            responseCode = "413",
            description = "Payload Too Large - Upload length provided exceeded the maximum allowed size"
        ),
        ApiResponse(
            responseCode = "415",
            description = "Unsupported Media Type - Invalid Tus-Resumable header: received X, supported Y"
        )
    ])
    @PostMapping("/uploads/")
    fun postUploads(
        @RequestHeader(value = "Tus-Resumable", required = false) tusResumable: String?,
        @RequestHeader(value = "Upload-Length", required = false) uploadLengthHeader: String?,
        @RequestHeader(value = "Upload-Metadata", required = false) uploadMetadataHeader: String?,
        @RequestHeader("Upload-Checksum", required = false) uploadChecksumHeader: String?

    ): ResponseEntity<Void> {
        val startTime = System.currentTimeMillis()

        if (tusResumable != TUS_VERSION) {
            logger.warn("event=post_invalid_tus_version receivedVersion={}", tusResumable)
            throw InvalidTusVersionException(tusResumable, TUS_VERSION)
        }

        val uploadLength = uploadLengthHeader?.toLongOrNull() ?: {
            logger.warn("event=post_missing_upload_length")
            throw UploadBadRequestException("Upload-Length header required")
        }()

        if (uploadLength > TUS_MAX_SIZE) {
            logger.warn("event=post_length_exceeded provided={} maxAllowed={}", uploadLength, TUS_MAX_SIZE)
            throw UploadLengthExceededException(uploadLength, TUS_MAX_SIZE)
        }

        val upload = uploadService.createUpload(
            uploadLength = uploadLength,
            metadataHeader = uploadMetadataHeader,
            uploadChecksumHeader
        )
        val location = ServletUriComponentsBuilder
            .fromCurrentRequest()
            .path("{id}")
            .buildAndExpand(upload.id)
            .toUriString()

        val responseHeaders = HttpHeaders().apply {
            add("Location", location)
            add("Tus-Resumable", TUS_VERSION)
            val expiresStr = DateTimeFormatter.RFC_1123_DATE_TIME.format(upload.expiresAt.atZone(ZoneOffset.UTC))
            add("Upload-Expires", expiresStr)
        }

        val duration = System.currentTimeMillis() - startTime
        logger.info(
            "event=post_upload_created uploadId={} location={} uploadLength={} checksumProvided={} durationMs={}",
            upload.id, location, uploadLength, !uploadChecksumHeader.isNullOrBlank(), duration
        )

        return ResponseEntity(responseHeaders, HttpStatus.CREATED)
    }

    @Operation(summary = "DELETE /uploads/{id}", description = "Deletes an existing upload")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "204",
            description = "No Content - Upload deleted successfully"
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - Upload with id ID not found"
        ),
        ApiResponse(
            responseCode = "415",
            description = "Unsupported Media Type - Invalid Tus-Resumable header: received X, supported Y"
        ),
        ApiResponse(
            responseCode = "503",
            description = "Service Unavailable - A storage error occurred during upload operation: x"
        )
    ])
    @DeleteMapping("/uploads/{id}")
    fun deleteUpload(
        @PathVariable id: String,
        @RequestHeader(value = "Tus-Resumable", required = false) tusResumable: String?
    ): ResponseEntity<Void> {
        val startTime = System.currentTimeMillis()

        if (tusResumable != TUS_VERSION) {
            logger.warn("event=delete_invalid_tus_version uploadId={} receivedVersion={}", id, tusResumable)
            throw InvalidTusVersionException(tusResumable, TUS_VERSION)
        }

        uploadService.deleteUpload(id)

        val duration = System.currentTimeMillis() - startTime
        val responseHeaders = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
        }

        logger.info("event=delete_upload_success uploadId={} durationMs={}", id, duration)

        return ResponseEntity(responseHeaders, HttpStatus.NO_CONTENT)
    }

    @Operation(summary = "PATCH /uploads/{id}", description = "Uploads a chunk to an existing upload")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "204",
            description = "No Content - Chunk uploaded successfully"
        ),
        ApiResponse(
            responseCode = "400",
            description = "Bad Request - Bad request for upload operation op"
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - Upload with id ID not found"
        ),
        ApiResponse(
            responseCode = "409",
            description = "Conflict - Conflict in upload operation: x"
        ),
        ApiResponse(
            responseCode = "409",
            description = "Conflict - Invalid upload offset: expected x, received y"
        ),
        ApiResponse(
            responseCode = "409",
            description = "Conflict - Offset mismatch for upload id: expected x, received y"
        ),
        ApiResponse(
            responseCode = "409",
            description = "Conflict - Upload id already completed"
        ),
        ApiResponse(
            responseCode = "410",
            description = "Gone - Upload has been removed or is no longer available"
        ),
        ApiResponse(
            responseCode = "412",
            description = "Precondition Failed - Invalid Tus-Resumable header: received X, supported Y"
        ),
        ApiResponse(
            responseCode = "415",
            description = "Unsupported Media Type - Unsupported Content-Type for TUS patch: X"
        ),
        ApiResponse(
            responseCode = "503",
            description = "Service Unavailable - A storage error occurred during upload operation: x"
        )
    ])
    @PatchMapping("/uploads/{id}")
    fun patchUpload(
        @PathVariable id: String,
        @RequestHeader("Tus-Resumable") tusVersion: String?,
        @RequestHeader("Upload-Offset") uploadOffset: Long?,
        @RequestHeader("Content-Type") contentType: String?,
        @RequestHeader("Upload-Checksum", required = false) uploadChecksumHeader: String?,
        @RequestBody(required = false) chunk: ByteArray?
    ): ResponseEntity<Void> {
        val startTime = System.currentTimeMillis()

        if (tusVersion != TUS_VERSION) {
            logger.warn("event=patch_invalid_tus_version uploadId={} receivedVersion={}", id, tusVersion)
            throw InvalidTusVersionException(tusVersion, TUS_VERSION)
        }
        if (contentType == null || !contentType.startsWith("application/offset+octet-stream")) {
            logger.warn("event=patch_invalid_content_type uploadId={} receivedType={}", id, contentType)
            throw UnsupportedTusMediaTypeException(contentType)
        }
        if (uploadOffset == null) {
            logger.warn("event=patch_missing_upload_offset uploadId={}", id)
            throw InvalidOffsetException(null, null)
        }
        if (chunk == null) {
            logger.warn("event=patch_missing_chunk uploadId={}", id)
            throw UploadBadRequestException("Chunk data required")
        }

        uploadChecksumHeader?.let { checksumHeader ->
            logger.debug("event=patch_checksum_validation uploadId={} checksumHeader={}", id, checksumHeader)
            val (algorithm, expectedChecksum) = checksumService.parseChecksumHeader(checksumHeader)

            val actualChecksum = checksumService.calculateChunkChecksum(chunk, algorithm)

            if (actualChecksum != expectedChecksum) {
                logger.error(
                    "event=patch_checksum_mismatch uploadId={} algorithm={} expected={} actual={}",
                    id, algorithm, expectedChecksum, actualChecksum
                )
                throw ChecksumMismatchException(id, checksumHeader, actualChecksum)
            }
            logger.debug("event=patch_checksum_verified uploadId={} algorithm={}", id, algorithm)
        }

        val updatedUpload = uploadService.patchUpload(
            uploadId = id,
            uploadOffsetHeader = uploadOffset,
            chunkStream = chunk?.inputStream() ?: throw UploadBadRequestException("Chunk data required"),
            chunkSize = chunk.size.toLong()
        )

        val duration = System.currentTimeMillis() - startTime
        val responseHeaders = HttpHeaders().apply {
            add("Upload-Offset", updatedUpload.toString())
            add("Tus-Resumable", TUS_VERSION)
        }

        logger.info(
            "event=patch_upload_success uploadId={} uploadOffset={} chunkSize={} totalParts={} durationMs={}",
            id, updatedUpload, chunk.size, uploadOffset / chunk.size + 1, duration
        )

        return ResponseEntity(responseHeaders, HttpStatus.NO_CONTENT)
    }
}