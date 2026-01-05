package it.polito.wa2.fileservice

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import it.polito.wa2.fileservice.controllers.FileController
import it.polito.wa2.fileservice.dtos.*
import it.polito.wa2.fileservice.services.FileService
import it.polito.wa2.fileservice.services.UploadService
import it.polito.wa2.fileservice.services.FileShareService
import java.time.Instant

class FileControllerUnitTests {
    @Test
    fun `listFiles returns paginated response with files`() {
        val fileService = Mockito.mock(FileService::class.java)
        val uploadService = Mockito.mock(UploadService::class.java)
        val fileShareService = Mockito.mock(FileShareService::class.java)
        val controller = FileController(fileService, uploadService, fileShareService)
        val pageable = PageRequest.of(0, 2)
        val now = Instant.now()
        val dto1 = FileSummaryDTO("id1", "file1.png", "image/png", 100L, now, now, "COMPLETED", "owner1")
        val dto2 = FileSummaryDTO("id2", "file2.png", "image/png", 200L, now, now, "COMPLETED", "owner2")
        val page = PageImpl(listOf(dto1, dto2), pageable, 2)
        // NOTE: FileService.getFiles(status, contentType, scope, pageable)
        Mockito.`when`(fileService.getFiles(null, null, null, pageable)).thenReturn(page)
        val response = controller.listFiles(null, null, null, pageable)
        assertEquals(200, response.statusCode.value())
        assertEquals(2, response.body!!.content.size)
        assertEquals("file1.png", response.body!!.content[0].filename)
        assertEquals("file2.png", response.body!!.content[1].filename)
    }

    @Test
    fun `getFile returns file details if exists`() {
        val fileService = Mockito.mock(FileService::class.java)
        val uploadService = Mockito.mock(UploadService::class.java)
        val fileShareService = Mockito.mock(FileShareService::class.java)
        val controller = FileController(fileService, uploadService, fileShareService)
        val detailDTO = Mockito.mock(FileDetailDTO::class.java)
        Mockito.`when`(fileService.getFileById("fileId")).thenReturn(detailDTO)
        val response = controller.getFile("fileId")
        assertEquals(200, response.statusCode.value())
        assertEquals(detailDTO, response.body)
    }

    @Test
    fun `updateFile returns updated file details`() {
        val fileService = Mockito.mock(FileService::class.java)
        val uploadService = Mockito.mock(UploadService::class.java)
        val fileShareService = Mockito.mock(FileShareService::class.java)
        val controller = FileController(fileService, uploadService, fileShareService)
        val detailDTO = Mockito.mock(FileDetailDTO::class.java)
        val request = UpdateFileRequest(filename = "updated.png")
        Mockito.`when`(fileService.updateFileMetadata("fileId", request)).thenReturn(detailDTO)
        val response = controller.updateFile("fileId", request)
        assertEquals(200, response.statusCode.value())
        assertEquals(detailDTO, response.body)
    }

    @Test
    fun `deleteFile returns no content`() {
        val fileService = Mockito.mock(FileService::class.java)
        val uploadService = Mockito.mock(UploadService::class.java)
        val fileShareService = Mockito.mock(FileShareService::class.java)
        val controller = FileController(fileService, uploadService, fileShareService)
        val response = controller.deleteFile("fileId")
        assertEquals(204, response.statusCode.value())
        assertNull(response.body)
        Mockito.verify(fileService).deleteFile("fileId")
    }

    @Test
    fun `listFiles returns empty page if no files exist`() {
        val fileService = Mockito.mock(FileService::class.java)
        val uploadService = Mockito.mock(UploadService::class.java)
        val fileShareService = Mockito.mock(FileShareService::class.java)
        val controller = FileController(fileService, uploadService, fileShareService)
        val pageable = PageRequest.of(0, 10)
        val page = PageImpl<FileSummaryDTO>(listOf(), pageable, 0)
        Mockito.`when`(fileService.getFiles(null, null, null, pageable)).thenReturn(page)
        val response = controller.listFiles(null, null, null, pageable)
        assertEquals(200, response.statusCode.value())
        assertEquals(0, response.body!!.content.size)
    }

    @Test
    fun `listFiles returns single file if only one exists`() {
        val fileService = Mockito.mock(FileService::class.java)
        val uploadService = Mockito.mock(UploadService::class.java)
        val fileShareService = Mockito.mock(FileShareService::class.java)
        val controller = FileController(fileService, uploadService, fileShareService)
        val pageable = PageRequest.of(0, 10)
        val now = Instant.now()
        val dto = FileSummaryDTO("id1", "single.png", "image/png", 123L, now, now, "COMPLETED", "owner1")
        val page = PageImpl(listOf(dto), pageable, 1)
        Mockito.`when`(fileService.getFiles(null, null, null, pageable)).thenReturn(page)
        val response = controller.listFiles(null, null, null, pageable)
        assertEquals(200, response.statusCode.value())
        assertEquals(1, response.body!!.content.size)
        assertEquals("single.png", response.body!!.content[0].filename)
    }
}
