package it.polito.wa2.fileservice

import io.minio.MinioClient
import it.polito.wa2.fileservice.exception.UploadBadRequestException
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import it.polito.wa2.fileservice.services.ChecksumService

class ChecksumServiceUnitTests {
    @Test
    fun `calculateChecksum returns correct SHA-256 base64`() {
        val minioClient = Mockito.mock(MinioClient::class.java)
        val service = ChecksumService(minioClient)
        val data = "testdata".toByteArray()
        val expected = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(data))
        val result = service.calculateChecksum(data, "SHA256")
        assertEquals(expected, result)
    }

    @Test
    fun `calculateChecksum returns correct SHA-1 base64`() {
        val minioClient = Mockito.mock(MinioClient::class.java)
        val service = ChecksumService(minioClient)
        val data = "testdata".toByteArray()
        val expected = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(data))
        val result = service.calculateChecksum(data, "SHA1")
        assertEquals(expected, result)
    }

    @Test
    fun `calculateChunkChecksum returns correct SHA-256 base64`() {
        val minioClient = Mockito.mock(MinioClient::class.java)
        val service = ChecksumService(minioClient)
        val chunk = "chunkdata".toByteArray()
        val expected = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(chunk))
        val result = service.calculateChunkChecksum(chunk, "SHA256")
        assertEquals(expected, result)
    }

    @Test
    fun `parseChecksumHeader returns algorithm and base64`() {
        val minioClient = Mockito.mock(MinioClient::class.java)
        val service = ChecksumService(minioClient)
        val header = "SHA256 abcdefg=="
        val (alg, base64) = service.parseChecksumHeader(header)
        assertEquals("SHA256", alg)
        assertEquals("abcdefg==", base64)
    }

    @Test
    fun `parseChecksumHeader throws on invalid format`() {
        val minioClient = Mockito.mock(MinioClient::class.java)
        val service = ChecksumService(minioClient)
        val header = "invalidheader"
        assertThrows(UploadBadRequestException::class.java) {
            service.parseChecksumHeader(header)
        }
    }

    @Test
    fun `updateDigest updates digest with stream data`() {
        val minioClient = Mockito.mock(MinioClient::class.java)
        val service = ChecksumService(minioClient)
        val data = "streamdata".toByteArray()
        val stream = ByteArrayInputStream(data)
        val digest = MessageDigest.getInstance("SHA-256")
        val expected = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(data))
        val method = ChecksumService::class.java.getDeclaredMethod("updateDigest", InputStream::class.java, MessageDigest::class.java)
        method.isAccessible = true
        method.invoke(service, stream, digest)
        val result = Base64.getEncoder().encodeToString(digest.digest())
        assertEquals(expected, result)
    }
}
