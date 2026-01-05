package it.polito.wa2.fileservice.services

import io.minio.*
import io.minio.messages.DeleteObject
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.io.InputStream

@Service
class StorageService(
    private val minioClient: MinioClient
) {

    private val logger = LoggerFactory.getLogger(StorageService::class.java)

    /**
     * Uploads a binary chunk to MinIO.
     */
    fun putObject(bucketName: String?, objectKey: String, data: InputStream, size: Long) {
        try {
            logger.info("event=put_object bucket={} object={} size={}", bucketName, objectKey, size)

            minioClient.putObject(
                PutObjectArgs.builder()
                    .bucket(bucketName)
                    .`object`(objectKey)
                    .stream(data, size, -1)
                    .contentType("application/offset+octet-stream")
                    .build()
            )
        } catch (e: Exception) {
            logger.error("event=put_object_failed bucket={} object={} error={}",
                bucketName, objectKey, e.message)
            throw e
        } finally {
            data.close()
        }
    }

    /**
     * Retrieves an object (as InputStream) from MinIO.
     */
    fun getObject(bucketName: String?, objectKey: String): InputStream {
        try {
            logger.info("event=get_object bucket={} object={}", bucketName, objectKey)
            return minioClient.getObject(
                GetObjectArgs.builder()
                    .bucket(bucketName)
                    .`object`(objectKey)
                    .build()
            )
        } catch (e: Exception) {
            logger.error("event=get_object_failed bucket={} object={} error={}",
                bucketName, objectKey, e.message)
            throw e
        }
    }

    /**
     * Deletes a single object from MinIO.
     */
    fun deleteObject(bucketName: String?, objectKey: String) {
        try {
            logger.info("event=delete_object bucket={} object={}", bucketName, objectKey)
            minioClient.removeObject(
                RemoveObjectArgs.builder()
                    .bucket(bucketName)
                    .`object`(objectKey)
                    .build()
            )
        } catch (e: Exception) {
            logger.warn("event=delete_object_failed bucket={} object={} error={}",
                bucketName, objectKey, e.message)
        }
    }

    /**
     * Deletes multiple objects
     * Ignores missing keys.
     */
    fun deleteObjects(bucketName: String?, keys: List<String>) {
        if (keys.isEmpty()) return
        logger.info("event=delete_objects bucket={} count={}", bucketName, keys.size)
        try {
            val deleteObjects = keys.map { DeleteObject(it) }
            val results = minioClient.removeObjects(
                RemoveObjectsArgs.builder()
                    .bucket(bucketName)
                    .objects(deleteObjects)
                    .build()
            )
            // iterate over possible deletion errors
            for (result in results) {
                try {
                    result.get() // trigger any error
                } catch (e: Exception) {
                    logger.warn("event=delete_object_error bucket={} error={}", bucketName, e.message)
                }
            }
        } catch (e: Exception) {
            logger.warn("event=delete_objects_failed bucket={} error={}", bucketName, e.message)
        }
    }

    fun listObjects(bucketName: String?, prefix: String): List<String> {
        val result = mutableListOf<String>()
        try {
            val objects = minioClient.listObjects(
                ListObjectsArgs.builder()
                    .bucket(bucketName)
                    .prefix(prefix)
                    .recursive(true)
                    .build()
            )
            for (item in objects) {
                result.add(item.get().objectName())
            }
        } catch (e: Exception) {
            logger.error("event=list_objects_failed bucket={} prefix={} error={}",
                bucketName, prefix, e.message)
        }
        return result
    }

    /**
     * Returns the size of an object in bytes, or null if the stat fails.
     */
    fun getObjectSize(bucketName: String?, objectKey: String): Long? {
        try {
            val stat = minioClient.statObject(
                StatObjectArgs.builder()
                    .bucket(bucketName)
                    .`object`(objectKey)
                    .build()
            )
            return stat.size()
        } catch (e: Exception) {
            logger.warn("event=stat_object_failed bucket={} object={} error={}", bucketName, objectKey, e.message)
            return null
        }
    }

    /**
     * Performs server-side composition of multiple objects into a final one.
     */
    fun composeObjects(bucketName: String?, finalObjectKey: String, sourceKeys: List<String>) {
        if (sourceKeys.isEmpty()) {
            logger.warn("event=compose_skipped bucket={} object={} reason=empty_sources",
                bucketName, finalObjectKey)
            return
        }
        logger.info("event=compose_objects bucket={} target={} parts={}", bucketName, finalObjectKey, sourceKeys.size)
        try {
            val sources = sourceKeys.map { key ->
                ComposeSource.builder().bucket(bucketName).`object`(key).build()
            }

            val args = ComposeObjectArgs.builder()
                .bucket(bucketName)
                .`object`(finalObjectKey)
                .sources(sources)
                .build()

            minioClient.composeObject(args)
        } catch (e: Exception) {
            logger.error("event=compose_failed bucket={} target={} error={}",
                bucketName, finalObjectKey, e.message)
            throw e
        }
    }
}
