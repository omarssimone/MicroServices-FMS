package it.polito.wa2.fileservice.services

import it.polito.wa2.fileservice.clients.AiProcessingServiceClient
import it.polito.wa2.fileservice.clients.UserServiceClient
import it.polito.wa2.fileservice.dtos.*
import it.polito.wa2.fileservice.entities.Upload
import it.polito.wa2.fileservice.entities.UploadStatus
import it.polito.wa2.fileservice.exception.AccessDeniedException
import it.polito.wa2.fileservice.exception.UploadNotFoundException
import it.polito.wa2.fileservice.repository.FileRepository
import it.polito.wa2.fileservice.repository.FileVersionRepository
import it.polito.wa2.fileservice.repository.UploadRepository
import it.polito.wa2.fileservice.utils.SecurityUtils
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.io.InputStream

@Service
class FileService(
    private val uploadRepository: UploadRepository,
    private val fileRepository: FileRepository,
    private val storageService: StorageService,
    private val userServiceClient: UserServiceClient,
    private val fileVersionRepository: FileVersionRepository,
    private val aiProcessingServiceClient: AiProcessingServiceClient
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun getFiles(
        status: UploadStatus?,
        contentType: String?,
        scope: String?,
        pageable: Pageable
    ): Page<FileSummaryDTO> {
        val userId = SecurityUtils.getAuthenticatedUserId()
        val startTime = System.currentTimeMillis()

        val filesPage = when {
            SecurityUtils.isAdmin() -> {
                if (contentType != null) fileRepository.findByLatestContentType(contentType, pageable)
                else fileRepository.findAll(pageable)
            }

            SecurityUtils.isManager() && scope == "department" -> {
                val dept = userServiceClient.getUserDepartment(userId)
                logger.info("event=get_department_files userId={} department={}", userId, dept)
                if (dept != null) {
                    val deptUsers = userServiceClient.getUsersInDepartment(dept)
                    val allDeptUsers = (deptUsers + userId).distinct()
                    logger.info("event=get_department_files_users department={} deptUsers={} allDeptUsers={}",
                        dept, deptUsers.size, allDeptUsers.size)
                    logger.info("event=get_department_files_users_detail allDeptUsers={}", allDeptUsers)
                    val result = fileRepository.findAllByOwnerIdIn(allDeptUsers, pageable)
                    logger.info("event=get_department_files_result filesFound={} totalElements={}",
                        result.content.size, result.totalElements)
                    result
                } else {
                    logger.warn("event=get_department_files_no_dept userId={}", userId)
                    Page.empty(pageable)
                }
            }

            scope == "personal" -> {
                // Solo i file di cui l'utente è proprietario
                fileRepository.findAllByOwnerIdIn(listOf(userId), pageable)
            }

            scope == "shared" -> {
                // Solo i file condivisi con l'utente (non di sua proprietà)
                fileRepository.findAllSharedWithUser(userId, pageable)
            }

            SecurityUtils.isManager() -> {
                val dept = userServiceClient.getUserDepartment(userId)
                if (dept != null) {
                    val deptUsers = userServiceClient.getUsersInDepartment(dept)
                    val allDeptUsers = deptUsers + userId
                    fileRepository.findAllVisibleForManager(allDeptUsers, userId, pageable)
                } else {
                    fileRepository.findAllVisibleForStaff(userId, pageable)
                }
            }

            else -> {
                fileRepository.findAllVisibleForStaff(userId, pageable)
            }
        }

        val duration = System.currentTimeMillis() - startTime
        logger.info(
            "event=get_files_filesrepo contentTypeFilter={} scope={} page={} size={} totalElements={} durationMs={}",
            contentType, scope, pageable.pageNumber, filesPage.size, filesPage.totalElements, duration
        )

        // Collect unique ownerIds from the page and resolve their full names
        val ownerIds = filesPage.content.mapNotNull { it.ownerId }.toSet()
        val ownerNameMap = mutableMapOf<String, String?>()
        for (ownerId in ownerIds) {
            val name = try {
                userServiceClient.getUserFullName(ownerId)
            } catch (e: Exception) {
                logger.warn("Could not fetch ownerName for $ownerId: ${e.message}")
                null
            }
            ownerNameMap[ownerId] = name
        }

        val dtoPage = filesPage.map { file ->
            val ownerName = file.ownerId?.let { ownerNameMap[it] }
            file.toSummaryDTO(userId, ownerName)
        }
        return dtoPage
    }

    fun getFileById(id: String): FileDetailDTO {
        val startTime = System.currentTimeMillis()
        val file = fileRepository.findById(id).orElseThrow {
            logger.warn("event=get_file_not_found fileId={}", id)
            UploadNotFoundException(id)
        }

        val duration = System.currentTimeMillis() - startTime
        logger.info(
            "event=get_file_success fileId={} versions={} durationMs={}",
            id, file.versions.size, duration
        )
        val userId = SecurityUtils.getAuthenticatedUserId()
        val canAccess = SecurityUtils.isAdmin() ||
                file.ownerId == userId ||
                file.shares.any { it.sharedWithUserId == userId }

        if (!canAccess) {
            throw AccessDeniedException("User $userId is not authorized to access file $id")
        }

        return file.toDetailDTO()
    }

    @Transactional
    fun updateFileMetadata(id: String, request: UpdateFileRequest): FileDetailDTO {
        // staff can update metadata only for their own files or files shared with them
        // managers can update the metadata of files owned by users in their department
        // admins can update any file
        val userId = SecurityUtils.getAuthenticatedUserId()
        val isAdmin = SecurityUtils.isAdmin()
        val isManager = SecurityUtils.isManager()

        val startTime = System.currentTimeMillis()
        // update the cached filename on File entity
        val file = fileRepository.findById(id).orElseThrow {
            logger.warn("event=update_file_not_found fileId={}", id)
            UploadNotFoundException(id)
        }
        val isSharedWithUser = file.shares.any { it.sharedWithUserId == userId }

        val canUpdate = when {
            isAdmin -> true
            file.ownerId == userId -> true                                    // owner
            isSharedWithUser -> true                                          // shared with user
            isManager -> {                                                    // manager: owner in their department
                val dept = userServiceClient.getUserDepartment(userId)
                if (dept != null) {
                    val deptUsers = userServiceClient.getUsersInDepartment(dept)
                    deptUsers.contains(file.ownerId)
                } else {
                    false
                }
            }
            else -> false
        }

        if (!canUpdate) {
            throw AccessDeniedException("User $userId is not authorized to update file $id")
        }


        request.filename?.let {
            logger.info("event=update_file_metadata fileId={} newFilename={}", id, it)
            file.latestFilename = it
            file.updatedAt = java.time.Instant.now()
        }

        val updated = fileRepository.save(file)
        val duration = System.currentTimeMillis() - startTime
        logger.info("event=update_file_success fileId={} durationMs={}", id, duration)

        return updated.toDetailDTO()
    }

    @Transactional
    fun deleteFile(id: String) {
        val startTime = System.currentTimeMillis()
        val file = fileRepository.findById(id).orElseThrow {
            logger.warn("event=delete_file_not_found fileId={}", id)
            UploadNotFoundException(id)
        }

        val userId = SecurityUtils.getAuthenticatedUserId()
        val isAdmin = SecurityUtils.isAdmin()
        val isManager = SecurityUtils.isManager()
        val isSharedWithUser = file.shares.any { it.sharedWithUserId == userId }

        val canDelete = when {
            isAdmin -> true
            file.ownerId == userId -> true
            isSharedWithUser -> true
            isManager -> {
                val dept = userServiceClient.getUserDepartment(userId)
                if (dept != null) {
                    val deptUsers = userServiceClient.getUsersInDepartment(dept)
                    deptUsers.contains(file.ownerId)
                } else {
                    false
                }
            }
            else -> false
        }

        if (!canDelete) {
            throw AccessDeniedException("User $userId is not authorized to delete file $id")
        }

        try {
            // collect object keys per bucket to delete
            val objectsByBucket: Map<String?, List<String>> = file.versions
                .groupBy { it.bucket }
                .mapValues { entry -> entry.value.mapNotNull { it.objectKey } }

            objectsByBucket.forEach { (bucket, keys) ->
                if (!bucket.isNullOrBlank() && keys.isNotEmpty()) {
                    storageService.deleteObjects(bucket, keys)
                    logger.info("event=delete_file_storage fileId={} bucket={} count={}", id, bucket, keys.size)
                }
            }

            // delete DB record (cascade will remove versions)
            fileRepository.delete(file)

            val duration = System.currentTimeMillis() - startTime
            logger.info("event=delete_file_success fileId={} durationMs={}", id, duration)
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - startTime
            logger.error("event=delete_file_failed fileId={} error={} durationMs={}", id, e.message, duration)
            throw e
        }
    }

    fun getFileStream(id: String): Pair<Upload, InputStream> {
        val startTime = System.currentTimeMillis()

        val versionById = fileVersionRepository.findById(id).orElse(null)

        val targetVersion = if (versionById != null) {
            versionById
        } else {
            val file = fileRepository.findById(id).orElseThrow {
                logger.warn("event=download_file_not_found fileId={}", id)
                UploadNotFoundException(id)
            }
            file.versions.lastOrNull() ?: throw IllegalStateException("No versions for file $id")
        }

        val upload = Upload(
            id = targetVersion.id,
            fileId = targetVersion.file?.id,
            createdAt = targetVersion.uploadedAt,
            completedAt = targetVersion.uploadedAt,
            uploadLength = targetVersion.size,
            currentOffset = targetVersion.size,
            filename = targetVersion.filename,
            contentType = targetVersion.contentType,
            checksum = targetVersion.checksum,
            bucket = targetVersion.bucket,
            objectKey = targetVersion.objectKey,
            finalChecksum = targetVersion.checksum,
            status = UploadStatus.COMPLETED
        )

        val objectKey = upload.objectKey ?: throw IllegalStateException("No objectKey for file $id")
        val stream = storageService.getObject(upload.bucket, objectKey)

        val duration = System.currentTimeMillis() - startTime
        logger.info(
            "event=download_stream_opened id={} objectKey={} size={} durationMs={}",
            id, objectKey, upload.uploadLength, duration
        )
        return upload to stream
    }

    /**
     * Return the filename to be used for downloads for a given file id (File entity).
     * Prefer the cached latestFilename in File, otherwise fall back to the latest FileVersion entry.
     */
    fun getFilenameForFileId(fileId: String): String {
        val file = fileRepository.findById(fileId).orElse(null)
        return file?.latestFilename ?: file?.versions?.lastOrNull()?.filename ?: "file"
    }

    /**
     * Return the content type to be used for downloads for a given file id (File entity).
     * Prefer the cached latestContentType in File, otherwise fall back to the latest FileVersion entry.
     */
    fun getContentTypeForFileId(fileId: String): String {
        val file = fileRepository.findById(fileId).orElse(null)
        return file?.latestContentType ?: file?.versions?.lastOrNull()?.contentType ?: MediaType.APPLICATION_OCTET_STREAM_VALUE
    }

    @Transactional
    fun saveAiMetadata(fileVersionId: String, request: SetAiMetadataRequest) {
        val version = fileVersionRepository.findById(fileVersionId)
            .orElseThrow { UploadNotFoundException("File version not found: $fileVersionId") }

        version.summary = request.summary
        version.sensitivity = request.sensitivity
        version.tags = request.tags.toMutableList()

        fileVersionRepository.save(version)
        logger.info("event=ai_metadata_saved fileVersionId={}", fileVersionId)
    }

    /**
     * Query documents using RAG (call to AIProcessingService)
     * Security: Collects all fileIds user has access to (owned + shared)
     */
    fun queryDocuments(request: DocumentQueryRequest): DocumentQueryResponse {
        val userId = SecurityUtils.getAuthenticatedUserId()
        logger.info("event=query_documents_request userId={} question='{}'", userId, request.question)

        // Collect all file IDs user has access to using existing queries:
        // 1. Use findAllVisibleForStaff to get ALL files accessible by user (owned + shared)
        //    This returns a Page, we need to extract all fileIds
        val accessibleFiles = mutableListOf<String>()

        // Get first page to determine total
        val firstPage = fileRepository.findAllVisibleForStaff(userId, Pageable.ofSize(100))
        accessibleFiles.addAll(firstPage.content.map { it.id })

        // If there are more pages, fetch them all
        var currentPage = 1
        while (currentPage < firstPage.totalPages) {
            val page = fileRepository.findAllVisibleForStaff(userId, Pageable.ofSize(100).withPage(currentPage))
            accessibleFiles.addAll(page.content.map { it.id })
            currentPage++
        }

        logger.info("User {} has access to {} files total", userId, accessibleFiles.size)

        // Call AIProcessingService with user ID and accessible file IDs
        // AIProcessingService will filter chunks to only these files
        return aiProcessingServiceClient.queryDocuments(userId, accessibleFiles, request)
    }
}
