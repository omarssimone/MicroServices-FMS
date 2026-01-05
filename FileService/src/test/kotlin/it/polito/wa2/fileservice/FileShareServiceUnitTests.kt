package it.polito.wa2.fileservice

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import io.mockk.*
import it.polito.wa2.fileservice.services.FileShareService
import it.polito.wa2.fileservice.repository.FileShareRepository
import it.polito.wa2.fileservice.repository.FileRepository
import it.polito.wa2.fileservice.clients.UserServiceClient
import it.polito.wa2.fileservice.entities.SharePermission

import it.polito.wa2.fileservice.exception.FileShareException
import it.polito.wa2.fileservice.exception.UploadNotFoundException

class FileShareServiceUnitTests {
    @Test
    fun `createShare throws if user does not exist`() {
        val fileShareRepository = Mockito.mock(FileShareRepository::class.java)
        val fileRepository = Mockito.mock(FileRepository::class.java)
        val userServiceClient = Mockito.mock(UserServiceClient::class.java)
        val service = FileShareService(fileShareRepository, fileRepository, userServiceClient)
        Mockito.`when`(fileRepository.findById("fileId")).thenReturn(java.util.Optional.of(Mockito.mock(it.polito.wa2.fileservice.entities.File::class.java)))
        Mockito.`when`(userServiceClient.userExists("userId")).thenReturn(false)
        assertThrows(FileShareException::class.java) {
            service.createShare("fileId", "userId", SharePermission.READ)
        }
    }

    @Test
    fun `createShare throws if already shared`() {
        val fileShareRepository = Mockito.mock(FileShareRepository::class.java)
        val fileRepository = Mockito.mock(FileRepository::class.java)
        val userServiceClient = Mockito.mock(UserServiceClient::class.java)
        val service = FileShareService(fileShareRepository, fileRepository, userServiceClient)

        mockkObject(it.polito.wa2.fileservice.utils.SecurityUtils)
        try {
            every { it.polito.wa2.fileservice.utils.SecurityUtils.getAuthenticatedUserId() } returns "callerId"
            every { it.polito.wa2.fileservice.utils.SecurityUtils.isAdmin() } returns false

            Mockito.`when`(fileRepository.findById("fileId"))
                .thenReturn(java.util.Optional.of(Mockito.mock(it.polito.wa2.fileservice.entities.File::class.java)))
            Mockito.`when`(userServiceClient.userExists("userId")).thenReturn(true)
            Mockito.`when`(fileShareRepository.existsByFile_IdAndSharedWithUserId("fileId", "userId")).thenReturn(true)

            assertThrows(FileShareException::class.java) {
                service.createShare("fileId", "userId", SharePermission.READ)
            }
        } finally {
            unmockkObject(it.polito.wa2.fileservice.utils.SecurityUtils)
        }
    }

    @Test
    fun `getFileShares throws if file does not exist`() {
        val fileShareRepository = Mockito.mock(FileShareRepository::class.java)
        val fileRepository = Mockito.mock(FileRepository::class.java)
        val userServiceClient = Mockito.mock(UserServiceClient::class.java)
        val service = FileShareService(fileShareRepository, fileRepository, userServiceClient)
        Mockito.`when`(fileRepository.existsById("fileId")).thenReturn(false)
        assertThrows(UploadNotFoundException::class.java) {
            service.getFileShares("fileId")
        }
    }
}

