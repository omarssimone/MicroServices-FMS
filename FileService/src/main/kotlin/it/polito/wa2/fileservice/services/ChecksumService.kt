package it.polito.wa2.fileservice.services

import io.minio.GetObjectArgs
import io.minio.MinioClient
import it.polito.wa2.fileservice.exception.UploadBadRequestException
import org.springframework.stereotype.Service
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64

@Service
class ChecksumService(private val minioClient: MinioClient) {

    fun verifyObjectChecksum(bucket: String, objectKey: String, checksumHeader: String): Boolean {
        val (algorithm, expectedBase64) = parseChecksumHeader(checksumHeader)
        val digest = MessageDigest.getInstance(algorithm)

        minioClient.getObject(
            GetObjectArgs.builder()
                .bucket(bucket)
                .`object`(objectKey)
                .build()
        ).use { stream ->
            updateDigest(stream, digest)
        }

        val actualBase64 = Base64.getEncoder().encodeToString(digest.digest())
        return actualBase64 == expectedBase64
    }

    fun calculateChecksum(data: ByteArray, algorithm: String): String {
        val normalizedAlgorithm = when (algorithm.uppercase()) {
            "SHA1" -> "SHA-1"
            "SHA256" -> "SHA-256"
            else -> algorithm
        }

        val digest = MessageDigest.getInstance(normalizedAlgorithm)
        digest.update(data)
        return Base64.getEncoder().encodeToString(digest.digest())
    }

    fun calculateChunkChecksum(chunk: ByteArray, algorithm: String): String {
        val normalizedAlgorithm = when (algorithm.uppercase()) {
            "SHA1" -> "SHA-1"
            "SHA256" -> "SHA-256"
            else -> algorithm
        }

        val digest = MessageDigest.getInstance(normalizedAlgorithm)
        digest.update(chunk)
        return Base64.getEncoder().encodeToString(digest.digest())
    }


    fun parseChecksumHeader(header: String): Pair<String, String> {
        if (header.isNullOrBlank()) {
            throw UploadBadRequestException()
        }

        val parts = header.trim().split(" ", limit = 2)
        //require(parts.size == 2) { "Invalid Upload-Checksum header format. Expected: 'algorithm base64checksum'" }

        if (parts.size != 2) {
            throw UploadBadRequestException("Invalid Upload-Checksum header format. Expected: 'algorithm base64checksum'")
        }

        return parts[0] to parts[1]
    }

    private fun updateDigest(stream: InputStream, digest: MessageDigest) {
        val buffer = ByteArray(8192)
        var bytesRead: Int
        while (stream.read(buffer).also { bytesRead = it } != -1) {
            digest.update(buffer, 0, bytesRead)
        }
    }
}
