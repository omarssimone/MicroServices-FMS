package it.polito.wa2.fileservice.controllers

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import it.polito.wa2.fileservice.dtos.*
import it.polito.wa2.fileservice.entities.UploadStatus
import it.polito.wa2.fileservice.services.FileService
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Sort
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody
import org.springframework.data.domain.Pageable
import it.polito.wa2.fileservice.controllers.BasicController
import it.polito.wa2.fileservice.services.FileShareService
import it.polito.wa2.fileservice.services.UploadService
import it.polito.wa2.fileservice.entities.SharePermission
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize


@Tag(name = "File API", description = "File API endpoints for managing uploaded files")
@RestController
@RequestMapping("/api/v1/files")
class FileController(
    private val fileService: FileService,
    private val uploadService: UploadService,
    private val fileShareService: FileShareService
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Operation(summary = "GET /api/v1/files", description = "Retrieves a paginated list of uploaded files with optional filtering by status and content type.")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "200",
            description = "OK - List of files retrieved successfully",
            content = [
                io.swagger.v3.oas.annotations.media.Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = io.swagger.v3.oas.annotations.media.Schema(implementation = PagedFileResponse::class)
                )
            ]
        )
    ])
    @GetMapping
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun listFiles(
        @RequestParam(required = false) status: UploadStatus?,
        @RequestParam(required = false) contentType: String?,
        @RequestParam(required = false) scope: String?,
        @PageableDefault(page = 0, size = 20, sort = ["createdAt"], direction = Sort.Direction.DESC)
        pageable: Pageable
    ): ResponseEntity<PagedFileResponse> {
        val startTime = System.currentTimeMillis()
        val result = fileService.getFiles(status, contentType, scope, pageable)

        val duration = System.currentTimeMillis() - startTime
        logger.info(
            "event=list_files status={} page={} size={} totalElements={} durationMs={}",
            status, pageable.pageNumber, result.size, result.totalElements, duration
        )

        return ResponseEntity.ok(
            PagedFileResponse(
                content = result.content,
                page = result.number,
                size = result.size,
                totalElements = result.totalElements,
                totalPages = result.totalPages
            )
        )
    }

    @Operation(summary = "GET /api/v1/files/{id}", description = "Retrieves metadata of a specific file by its ID.")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "200",
            description = "OK - File metadata retrieved successfully",
            content = [
                io.swagger.v3.oas.annotations.media.Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = io.swagger.v3.oas.annotations.media.Schema(implementation = FileDetailDTO::class)
                )
            ]
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - Upload with id not found",
        )
    ])
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun getFile(@PathVariable id: String): ResponseEntity<FileDetailDTO> {
        val startTime = System.currentTimeMillis()
        val file = fileService.getFileById(id)
        val duration = System.currentTimeMillis() - startTime
        logger.info("event=get_file_details fileId={} durationMs={}", id, duration)
        return ResponseEntity.ok(file)
    }

    @Operation(summary = "PATCH /api/v1/files/{id}", description = "Updates metadata of a specific file by its ID.")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "200",
            description = "OK - File metadata updated successfully",
            content = [
                io.swagger.v3.oas.annotations.media.Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = io.swagger.v3.oas.annotations.media.Schema(implementation = FileDetailDTO::class)
                )
            ]
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - Upload with id not found",
        )
    ])
    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun updateFile(
        @PathVariable id: String,
        @RequestBody request: UpdateFileRequest
    ): ResponseEntity<FileDetailDTO> {
        val startTime = System.currentTimeMillis()
        val updated = fileService.updateFileMetadata(id, request)
        val duration = System.currentTimeMillis() - startTime
        logger.info("event=patch_file fileId={} durationMs={}", id, duration)
        return ResponseEntity.ok(updated)
    }

    @Operation(summary = "DELETE /api/v1/files/{id}", description = "Deletes a specific file by its ID.")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "204",
            description = "No Content - File deleted successfully"
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - Upload with id not found",
        )
    ])
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun deleteFile(@PathVariable id: String): ResponseEntity<Void> {
        val startTime = System.currentTimeMillis()
        fileService.deleteFile(id)
        val duration = System.currentTimeMillis() - startTime
        logger.info("event=delete_file fileId={} durationMs={}", id, duration)
        return ResponseEntity.noContent().build()
    }

    @Operation(summary = "GET /api/v1/files/{id}/download", description = "Downloads the file content for a specific file by its ID.")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "200",
            description = "OK - File downloaded successfully",
            content = [
                io.swagger.v3.oas.annotations.media.Content(mediaType = "application/octet-stream")
            ]
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - Upload with id not found",
        )
    ])
    @GetMapping("/{id}/download")
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff', 'ai-worker')")
    fun downloadFile(@PathVariable id: String): ResponseEntity<StreamingResponseBody> {
        val startTime = System.currentTimeMillis()
        val (upload, inputStream) = fileService.getFileStream(id)

        val streamingBody = StreamingResponseBody { outputStream ->
            inputStream.use { input ->
                input.copyTo(outputStream)
            }
        }

        // filename and content type are stored in File / FileVersion; FileService exposes helper methods
        val filename = upload.fileId?.let { fileService.getFilenameForFileId(it) } ?: "file"
        val ct = upload.fileId?.let { fileService.getContentTypeForFileId(it) } ?: MediaType.APPLICATION_OCTET_STREAM_VALUE

        val duration = System.currentTimeMillis() - startTime
        logger.info(
            "event=download_file_start fileId={} filename={} size={} contentType={} durationMs={}",
            id, filename, upload.uploadLength, ct, duration
        )

        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(ct))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"$filename\"")
            .header(HttpHeaders.CONTENT_LENGTH, upload.uploadLength?.toString() ?: "0")
            .body(streamingBody)
    }

    @Operation(summary = "POST /api/v1/files/{fileId}/versions", description = "Create a new upload for a new version of an existing file")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "201",
            description = "Created - New upload for file version created successfully",
            content = []
        ),
        ApiResponse(
            responseCode = "412",
            description = "Precondition Failed - Invalid Tus version",
        ),
        ApiResponse(
            responseCode = "400",
            description = "Bad Request - Invalid request headers",
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - File with id not found",
        )
    ])
    @PostMapping("/{fileId}/versions")
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun createFileVersion(
        @PathVariable fileId: String,
        @RequestHeader(value = "Tus-Resumable", required = false) tusResumable: String?,
        @RequestHeader(value = "Upload-Length", required = false) uploadLengthHeader: String?,
        @RequestHeader(value = "Upload-Metadata", required = false) uploadMetadataHeader: String?,
        @RequestHeader("Upload-Checksum", required = false) uploadChecksumHeader: String?
    ): ResponseEntity<Void> {
        val startTime = System.currentTimeMillis()

        if (tusResumable != BasicController.TUS_VERSION) {
            logger.warn("event=post_invalid_tus_version receivedVersion={}", tusResumable)
            throw it.polito.wa2.fileservice.exception.InvalidTusVersionException(tusResumable, BasicController.TUS_VERSION)
        }

        val uploadLength = uploadLengthHeader?.toLongOrNull() ?: run {
            logger.warn("event=post_missing_upload_length_for_version fileId={}", fileId)
            throw it.polito.wa2.fileservice.exception.UploadBadRequestException("Upload-Length header required")
        }

        val upload = uploadService.createUploadForFile(fileId, uploadLength, uploadMetadataHeader, uploadChecksumHeader)

        val location = org.springframework.web.servlet.support.ServletUriComponentsBuilder
            .fromCurrentRequest()
            .replacePath("/uploads/")
            .path("{id}")
            .buildAndExpand(upload.id)
            .toUriString()

        val responseHeaders = org.springframework.http.HttpHeaders().apply {
            add("Location", location)
            add("Tus-Resumable", BasicController.TUS_VERSION)
            add("Upload-Expires", java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(upload.expiresAt.atZone(java.time.ZoneOffset.UTC)))
        }

        val duration = System.currentTimeMillis() - startTime
        logger.info("event=post_version_upload_created fileId={} uploadId={} location={} durationMs={}", fileId, upload.id, location, duration)

        return ResponseEntity(responseHeaders, org.springframework.http.HttpStatus.CREATED)
    }

    @Operation(summary = "GET /api/v1/files/{id}/shares", description = "Retrieves all shares for a specific file")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "200",
            description = "OK - List of file shares retrieved successfully",
            content = [
                io.swagger.v3.oas.annotations.media.Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = io.swagger.v3.oas.annotations.media.Schema(implementation = FileShareDTO::class)
                )
            ]
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - Upload with id not found",
        )
    ])
    @GetMapping("/{id}/shares")
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun getFileShares(@PathVariable id: String): ResponseEntity<List<FileShareDTO>> {
        val shares = fileShareService.getFileShares(id)
        return ResponseEntity.ok(shares)
    }

    @Operation(summary = "POST /api/v1/files/{id}/shares", description = "Create a new share for a file")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "201",
            description = "Created - File share created successfully",
            content = [
                io.swagger.v3.oas.annotations.media.Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = io.swagger.v3.oas.annotations.media.Schema(implementation = FileShareDTO::class)
                )
            ]
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - Upload with id not found",
        ),
        ApiResponse(
            responseCode = "400",
            description = "Bad Request - User does not exist or share already exists",
        )
    ])
    @PostMapping("/{id}/shares")
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun createShare(
        @PathVariable id: String,
        @RequestParam userId: String,
        @RequestParam permission: SharePermission
    ): ResponseEntity<FileShareDTO> {
        val share = fileShareService.createShare(id, userId, permission)
        return ResponseEntity.status(HttpStatus.CREATED).body(share)
    }

    @Operation(summary = "GET /api/v1/files/shared-with/{userId}", description = "Get all files shared with a specific user")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "200",
            description = "OK - List of files shared with user retrieved successfully",
            content = [
                io.swagger.v3.oas.annotations.media.Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = io.swagger.v3.oas.annotations.media.Schema(implementation = SharedFileDTO::class)
                )
            ]
        )
    ])
    @GetMapping("/shared-with/{userId}")
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun getFilesSharedWithUser(@PathVariable userId: String): ResponseEntity<List<SharedFileDTO>> {
        val files = fileShareService.getFilesSharedWithUser(userId)
        return ResponseEntity.ok(files)
    }

    @Operation(summary = "DELETE /api/v1/files/{id}/shares/{shareId}", description = "Delete a file share")
    @ApiResponses(value = [
        ApiResponse(
            responseCode = "204",
            description = "No Content - File share deleted successfully"
        ),
        ApiResponse(
            responseCode = "404",
            description = "Not Found - File share or file not found",
        )
    ])
    @DeleteMapping("/{id}/shares/{shareId}")
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun deleteShare(
        @PathVariable id: String,
        @PathVariable shareId: String
    ): ResponseEntity<Void> {
        fileShareService.deleteShare(id, shareId)
        return ResponseEntity.noContent().build()
    }

    @Operation(
        summary = "POST /api/v1/files/{fileVersionId}/ai-metadata",
        description = "Store AI-generated metadata for a specific file version."
    )
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "OK - AI metadata saved successfully"),
        ApiResponse(responseCode = "400", description = "Bad Request - Invalid payload"),
        ApiResponse(responseCode = "404", description = "Not Found - File version not found")
    ])
    @PostMapping("/{fileVersionId}/ai-metadata")
    @PreAuthorize("hasRole('ai-worker')")
    fun setAiMetadata(
        @PathVariable fileVersionId: String,
        @RequestBody request: SetAiMetadataRequest
    ): ResponseEntity<Void> {
        val startTime = System.currentTimeMillis()
        fileService.saveAiMetadata(fileVersionId, request)
        val duration = System.currentTimeMillis() - startTime
        logger.info("event=set_ai_metadata fileVersionId={} durationMs={}", fileVersionId, duration)
        return ResponseEntity.ok().build()
    }

    @Operation(
        summary = "POST /api/v1/files/query",
        description = "Query documents using RAG"
    )
    @PostMapping("/query")
    @PreAuthorize("hasAnyRole('user', 'staff', 'manager', 'admin')")
    fun queryDocuments(
        @RequestBody request: it.polito.wa2.fileservice.dtos.DocumentQueryRequest
    ): ResponseEntity<it.polito.wa2.fileservice.dtos.DocumentQueryResponse> {
        val response = fileService.queryDocuments(request)
        return ResponseEntity.ok(response)
    }
}