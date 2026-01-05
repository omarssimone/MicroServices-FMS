package it.polito.wa2.fileservice.config

import io.minio.BucketExistsArgs
import io.minio.MakeBucketArgs
import io.minio.MinioClient
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class MinioConfig {
        private val log = LoggerFactory.getLogger(javaClass)

    @Bean
    fun minioInitializer(minioClient: MinioClient): ApplicationRunner = ApplicationRunner {
        val bucketName = "uploads"
        try {
            val exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build())
            if (!exists) {
                log.info("Creating MinIO bucket: $bucketName")
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build())
                log.info("MinIO bucket created successfully: $bucketName")
            } else {
                log.info("MinIO bucket already exists: $bucketName")
            }
        } catch (e: Exception) {
            log.error("Failed to create MinIO bucket: $bucketName", e)
            throw e
        }
    }

    @Value("\${minio.url}")
    private lateinit var minioUrl: String

    @Value("\${minio.access-key}")
    private lateinit var accessKey: String

    @Value("\${minio.secret-key}")
    private lateinit var secretKey: String

    @Bean
    fun minioClient(): MinioClient {
        return MinioClient.builder()
            .endpoint(minioUrl)
            .credentials(accessKey, secretKey)
            .build()
    }
}
