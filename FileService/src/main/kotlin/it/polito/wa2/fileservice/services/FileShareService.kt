package it.polito.wa2.fileservice.services

import it.polito.wa2.fileservice.clients.UserServiceClient
import it.polito.wa2.fileservice.dtos.*
import it.polito.wa2.fileservice.entities.FileShare
import it.polito.wa2.fileservice.entities.SharePermission
import it.polito.wa2.fileservice.exception.AccessDeniedException
import it.polito.wa2.fileservice.exception.FileShareException
import it.polito.wa2.fileservice.exception.UploadNotFoundException
import it.polito.wa2.fileservice.repository.FileRepository
import it.polito.wa2.fileservice.repository.FileShareRepository
import it.polito.wa2.fileservice.utils.SecurityUtils
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import kotlin.collections.contains

@Service
class FileShareService(
    private val fileShareRepository: FileShareRepository,
    private val fileRepository: FileRepository,
    private val userServiceClient: UserServiceClient
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    private fun isAdmin() = SecurityUtils.isAdmin()
    private fun isManager() = SecurityUtils.isManager()
    private fun currentUserId() = SecurityUtils.getAuthenticatedUserId()

    private fun managerDeptUsers(userId: String): Set<String> {
        val dept = userServiceClient.getUserDepartment(userId) ?: return emptySet()
        return userServiceClient.getUsersInDepartment(dept).toSet()
    }

    @Transactional
    fun createShare(fileId: String, userIdOrEmail: String, permission: SharePermission): FileShareDTO {
        val file = fileRepository.findById(fileId)
            .orElseThrow { UploadNotFoundException(fileId) }

        // Resolve userIdOrEmail to actual userId
        val userId = resolveUserId(userIdOrEmail)
            ?: throw FileShareException("User with id or email '$userIdOrEmail' does not exist")

        if (fileShareRepository.existsByFile_IdAndSharedWithUserId(fileId, userId)) {
            throw FileShareException("Share already exists for user $userId on file $fileId")
        }

        val caller = currentUserId()
        val admin = isAdmin()
        val manager = isManager()

        val canCreate = when {
            admin -> true
            manager -> {
                val deptUsers = managerDeptUsers(caller)
                deptUsers.contains(file.ownerId)
            }
            else -> file.ownerId == caller
        }

        if (!canCreate) {
            throw AccessDeniedException("User $caller is not authorized to create share for file $fileId")
        }

        val share = FileShare(
            file = file,
            sharedWithUserId = userId,
            permission = permission
        )

        val saved = fileShareRepository.save(share)
        logger.info("event=share_created fileId={} userId={} permission={}", fileId, userId, permission)

        return saved.toDTO()
    }

    /**
     * Resolve user identifier (UUID or email) to user ID
     * Returns the user ID if found, null otherwise
     */
    private fun resolveUserId(userIdOrEmail: String): String? {
        // Check if it's a valid UUID format
        return if (isValidUUID(userIdOrEmail)) {
            // It's a UUID, check if user exists
            if (userServiceClient.userExists(userIdOrEmail)) userIdOrEmail else null
        } else {
            // Assume it's an email, try to find user
            userServiceClient.getUserIdByEmail(userIdOrEmail)
        }
    }

    /**
     * Check if string is a valid UUID
     */
    private fun isValidUUID(str: String): Boolean {
        return try {
            java.util.UUID.fromString(str)
            true
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    @Transactional(readOnly = true)
    fun getFileShares(fileId: String): List<FileShareDTO> {
        val file = fileRepository.findById(fileId)
            .orElseThrow { UploadNotFoundException(fileId) }

        val caller = currentUserId()
        val admin = isAdmin()
        val manager = isManager()

        val canView = when {
            admin -> true
            file.ownerId == caller -> true
            manager -> {
                val deptUsers = managerDeptUsers(caller)
                deptUsers.contains(file.ownerId)
            }
            else -> false
        }

        if (!canView) {
            throw AccessDeniedException("User $caller is not authorized to view shares for file $fileId")
        }

        return fileShareRepository.findByFile_Id(fileId).map { it.toDTO() }
    }

    @Transactional(readOnly = true)
    fun getFilesSharedWithUser(userId: String): List<SharedFileDTO> {
        val caller = currentUserId()
        val admin = isAdmin()
        val manager = isManager()

        val allShares = fileShareRepository.findBySharedWithUserId(userId)

        val filtered = when {
            admin -> allShares
            userId == caller -> allShares
            manager -> {
                val deptUsers = managerDeptUsers(caller)
                allShares.filter { share -> share.file?.ownerId?.let { deptUsers.contains(it) } ?: false }
            }
            else -> {
                // staff requesting shares of other user: return only shares where caller is owner of the file
                allShares.filter { share -> share.file?.ownerId == caller }
            }
        }

        return filtered.map { share ->
            val file = share.file!!
            val latest = file.versions.lastOrNull()
            val ownerName = file.ownerId?.let { userServiceClient.getUserFullName(it) }
            SharedFileDTO(
                shareId = share.id,
                fileId = file.id,
                filename = file.latestFilename ?: latest?.filename,
                contentType = file.latestContentType ?: latest?.contentType,
                size = latest?.size,
                permission = share.permission,
                sharedAt = share.createdAt,
                ownerId = file.ownerId ?: "",
                ownerName = ownerName,
                isOwner = file.ownerId == userId
            )
        }
    }

    @Transactional
    fun deleteShare(fileId: String, shareId: String) {
        val share = fileShareRepository.findById(shareId)
            .orElseThrow { FileShareException("File with id $shareId not found") }

        if (share.file?.id != fileId) {
            throw FileShareException("Share $shareId does not belong to file $fileId")
        }

        val file = share.file ?: throw FileShareException("Share $shareId has no associated file")

        val caller = currentUserId()
        val admin = isAdmin()
        val manager = isManager()

        val canDelete = when {
            admin -> true
            file.ownerId == caller -> true
            manager -> {
                val deptUsers = managerDeptUsers(caller)
                deptUsers.contains(file.ownerId)
            }
            else -> false
        }

        if (!canDelete) {
            throw AccessDeniedException("User $caller is not authorized to delete share $shareId for file $fileId")
        }

        fileShareRepository.delete(share)
        logger.info("event=share_deleted fileId={} shareId={}", fileId, shareId)
    }
}
