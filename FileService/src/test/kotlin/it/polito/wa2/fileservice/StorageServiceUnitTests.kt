package it.polito.wa2.fileservice

import io.minio.MinioClient
import it.polito.wa2.fileservice.services.StorageService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import java.io.ByteArrayInputStream
import io.minio.GetObjectResponse

class StorageServiceUnitTests {
    @Test
    fun testPutObjectCallsMinioClientPutObject() {
        val minioClient = Mockito.mock(MinioClient::class.java)
        val service = StorageService(minioClient)
        val data = ByteArrayInputStream("data".toByteArray())
        service.putObject("bucket", "key", data, 4)
        Mockito.verify(minioClient).putObject(Mockito.any())
    }

    @Test
    fun testGetObjectCallsMinioClientGetObject() {
        val minioClient = Mockito.mock(MinioClient::class.java)
        val service = StorageService(minioClient)
        val mockResponse = Mockito.mock(GetObjectResponse::class.java)
        Mockito.`when`(minioClient.getObject(Mockito.any())).thenReturn(mockResponse)
        val result = service.getObject("bucket", "key")
        assertNotNull(result)
        Mockito.verify(minioClient).getObject(Mockito.any())
    }
}
