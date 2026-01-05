package it.polito.wa2.fileservice

import it.polito.wa2.fileservice.repository.UploadRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.*
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import java.net.URI
import java.security.MessageDigest
import java.util.Base64
import kotlin.random.Random
import it.polito.wa2.fileservice.config.TestSecurityConfig
import org.springframework.context.annotation.Import

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["spring.profiles.active=test"])
@Import(TestSecurityConfig::class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class TusE2ETests {

    companion object {
        @Container
        val postgres = PostgreSQLContainer("postgres:15-alpine")
            .apply {
                withDatabaseName("testdb")
                withUsername("test_file")
                withPassword("test_pass")
            }

        @Container
        val minio = GenericContainer("minio/minio:latest")
            .apply {
                withExposedPorts(9000)
                withEnv("MINIO_ROOT_USER", "minio")
                withEnv("MINIO_ROOT_PASSWORD", "minio123")
                withCommand("server", "/data")
            }

        @JvmStatic
        @DynamicPropertySource
        fun overrideProps(registry: DynamicPropertyRegistry) {
            try {
                if (!postgres.isRunning) postgres.start()
                if (!minio.isRunning) minio.start()

                registry.add("spring.datasource.url", postgres::getJdbcUrl)
                registry.add("spring.datasource.username", postgres::getUsername)
                registry.add("spring.datasource.password", postgres::getPassword)

                registry.add("minio.url") { "http://${minio.host}:${minio.getMappedPort(9000)}" }
                registry.add("minio.access-key") { "minio" }
                registry.add("minio.secret-key") { "minio123" }
                registry.add("minio.bucket") { "uploads" }

                registry.add("keycloak.base-url") { "http://localhost:8080" }
                registry.add("keycloak.realm") { "test-realm" }
                registry.add("keycloak.client-id") { "test-client" }
                registry.add("keycloak.client-secret") { "test-secret" }
                registry.add("keycloak.token-uri") { "http://localhost:8080/realms/test-realm/protocol/openid-connect/token" }
            } catch (e: Exception) {
                throw IllegalStateException("Errore configurazione test containers", e)
            }
        }

    }

    @LocalServerPort
    private var port: Int = 0

    @Autowired
    lateinit var restTemplate: TestRestTemplate

    @Autowired
    lateinit var uploadRepository: UploadRepository

    private val basePathFile get() = "http://localhost:$port/api/v1/files"
    private val basePathBasic get() = "http://localhost:$port/uploads"

    private fun sha256Base64(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return Base64.getEncoder().encodeToString(digest)
    }

    private val TUS_VERSION = "1.0.0"

    private var createdUploadId: String? = null
    private var createdUploadLength: Long = 0L

    @Test
    @Order(1)
    fun `option request returns 204`() {
        val headers = HttpHeaders()
        val entity = HttpEntity<String>(null, headers)
        val response = restTemplate.exchange(basePathBasic, HttpMethod.OPTIONS, entity, String::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NO_CONTENT)
        assertThat(response.headers["Tus-Version"]).isNotEmpty
        assertThat(response.headers["Tus-Max-Size"]).isNotEmpty
        assertThat(response.headers["Access-Control-Allow-Methods"]).isNotEmpty
    }

    @Test
    @Order(2)
    fun `post uploads missing tus header returns InvalidTusVersion (415 or mapped)`() {
        val headers = HttpHeaders().apply {
            contentType = MediaType.APPLICATION_JSON
            // no Tus-Resumable
            add("Upload-Length", "100")
        }
        val response = restTemplate.postForEntity("$basePathBasic/", HttpEntity(null, headers), Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.PRECONDITION_FAILED)
    }

    @Test
    @Order(3)
    fun `post uploads missing Upload-Length returns 400`() {
        val headers = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
        }
        val response = restTemplate.postForEntity("$basePathBasic/", HttpEntity(null, headers), Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.BAD_REQUEST)
    }

    @Test
    @Order(5)
    fun `post uploads creates upload returns 201 with Location and Upload-Expires`() {
        val length = 1024L
        val headers = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Length", length.toString())
            add("Upload-Metadata", "filename dGVzdC50eHQ=")
        }
        val response = restTemplate.postForEntity("$basePathBasic/", HttpEntity(null, headers), Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.CREATED)
        val location = response.headers.location ?: response.headers["Location"]?.firstOrNull()?.let { URI(it) }
        assertThat(location).isNotNull

        // extract id from location path
        val id = location?.path?.substringAfterLast("/") ?: error("Location non trovata")
        createdUploadId = id
        createdUploadLength = length
        assertThat(response.headers["Upload-Expires"]).isNotEmpty
    }

    @Test
    @Order(6)
    fun `head existing upload returns 204 and headers`() {
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!
        val response = restTemplate.exchange("$basePathBasic/$id", HttpMethod.HEAD, HttpEntity.EMPTY, Void::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NO_CONTENT)
        assertThat(response.headers["Tus-Resumable"]).isNotEmpty
        assertThat(response.headers["Upload-Offset"]).isNotEmpty
    }

    @Test
    @Order(7)
    fun `head non existing upload returns 404`() {
        val response = restTemplate.exchange("$basePathBasic/00000000-0000-0000-0000-000000000000", HttpMethod.HEAD, HttpEntity.EMPTY, Void::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
    }

    @Test
    @Order(8)
    fun `patch with missing tusVersion returns 412`() {
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!
        val headers = HttpHeaders().apply {
            add("Upload-Offset", "0")
            add("Content-Type", "application/offset+octet-stream")
        }
        val entity = HttpEntity("data".toByteArray(), headers)
        val response = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, entity, String::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.PRECONDITION_FAILED)
    }

    @Test
    @Order(9)
    fun `patch with wrong Content-Type returns 415`() {
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!
        val headers = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", "0")
            add("Content-Type", "application/json")
        }
        val entity = HttpEntity("data".toByteArray(), headers)
        val response = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, entity, String::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    }

    @Test
    @Order(10)
    fun `patch missing Upload-Offset returns 409`() {
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!
        val headers = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Content-Type", "application/offset+octet-stream")
        }
        val entity = HttpEntity("abc".toByteArray(), headers)
        val response = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, entity, String::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.CONFLICT)
    }

    @Test
    @Order(11)
    fun `patch with offset mismatch returns 409`() {
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!
        val headers = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", "1") // should be 0
            add("Content-Type", "application/offset+octet-stream")
        }
        val chunk = "hello".toByteArray()
        val entity = HttpEntity(chunk, headers)
        val response = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, entity, String::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.CONFLICT)
    }

    @Test
    @Order(12)
    fun `patch with checksum mismatch returns 400`() {
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!
        val headers = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", "0")
            add("Content-Type", "application/offset+octet-stream")
            add("Upload-Checksum", "sha256 deadbeef") // intentionally wrong
        }
        val chunk = "some bytes".toByteArray()
        val entity = HttpEntity(chunk, headers)
        val response = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, entity, String::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.BAD_REQUEST)
    }

    @Test
    @Order(13)
    fun `patch correct path with correct checksum returns 204 and updates offset`() {
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!
        val chunk = ByteArray(512) { Random.nextBytes(1)[0] } // some binary
        val checksum = sha256Base64(chunk)
        val headers = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", "0")
            add("Content-Type", "application/offset+octet-stream")
            add("Upload-Checksum", "sha256 $checksum")
        }
        val entity = HttpEntity(chunk, headers)
        val response = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, entity, Void::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NO_CONTENT)
        val newOffset = response.headers["Upload-Offset"]?.firstOrNull()?.toLongOrNull()
        assertThat(newOffset).isNotNull
        assertThat(newOffset!!).isGreaterThan(0L)
    }

    @Test
    @Order(14)
    fun `patch until completion then HEAD returns final offset`() {
        // complete the upload by sending remaining bytes up to createdUploadLength
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!

        // read current offset from HEAD
        val headResp = restTemplate.exchange("$basePathBasic/$id", HttpMethod.HEAD, HttpEntity.EMPTY, Void::class.java)
        assertThat(headResp.statusCode).isEqualTo(HttpStatus.NO_CONTENT)
        val currentOffset = headResp.headers["Upload-Offset"]?.firstOrNull()?.toLongOrNull() ?: 0L
        val remaining = (createdUploadLength - currentOffset).coerceAtLeast(0L)
        if (remaining > 0) {
            // send in one chunk
            val chunk = ByteArray(remaining.toInt()) { 1 }
            val checksum = sha256Base64(chunk)
            val headers = HttpHeaders().apply {
                add("Tus-Resumable", TUS_VERSION)
                add("Upload-Offset", currentOffset.toString())
                add("Content-Type", "application/offset+octet-stream")
                add("Upload-Checksum", "sha256 $checksum")
            }
            val entity = HttpEntity(chunk, headers)
            val resp = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, entity, Void::class.java)

            assertThat(resp.statusCode).isEqualTo(HttpStatus.NO_CONTENT)
            val finalOffset = resp.headers["Upload-Offset"]?.firstOrNull()?.toLongOrNull()
            assertThat(finalOffset).isEqualTo(createdUploadLength)
        }
        val finalHead = restTemplate.exchange("$basePathBasic/$id", HttpMethod.HEAD, HttpEntity.EMPTY, Void::class.java)
        assertThat(finalHead.statusCode).isIn(HttpStatus.NO_CONTENT, HttpStatus.GONE, HttpStatus.NOT_FOUND)
    }

    @Test
    @Order(15)
    fun `delete upload with wrong tus version returns 412`() {
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!
        val headers = HttpHeaders().apply { add("Tus-Resumable", "0.0.0") }
        val response = restTemplate.exchange("$basePathBasic/$id", HttpMethod.DELETE, HttpEntity(null, headers), Void::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.PRECONDITION_FAILED)
    }

    @Test
    @Order(16)
    fun `delete upload success returns 204`() {
        assertThat(createdUploadId).isNotNull
        val id = createdUploadId!!
        val headers = HttpHeaders().apply { add("Tus-Resumable", TUS_VERSION) }
        val response = restTemplate.exchange("$basePathBasic/$id", HttpMethod.DELETE, HttpEntity(null, headers), Void::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NO_CONTENT)
        // subsequent HEAD should be 404 or 410 depending on implementation
        val headAfter = restTemplate.exchange("$basePathBasic/$id", HttpMethod.HEAD, HttpEntity.EMPTY, Void::class.java)
        assertThat(headAfter.statusCode).isIn(HttpStatus.NOT_FOUND, HttpStatus.GONE)
    }

    @Test
    @Order(17)
    fun `list files initially returns 200 with pageable structure`() {
        val response = restTemplate.getForEntity(basePathFile, Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        val body = response.body
        assertThat(body).isNotNull
    }

    var createId : String? = null

    @Test
    @Order(18)
    fun `get specific file detail returns 200`() {
        // create a new upload to have a file in the system
        val length = 256L
        val headersPost = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Length", length.toString())
            add("Upload-Metadata", "filename ZmlsZTMudHh0") // filename file2.txt
        }
        val postResp = restTemplate.postForEntity("$basePathBasic/", HttpEntity(null, headersPost), Map::class.java)
        assertThat(postResp.statusCode).isEqualTo(HttpStatus.CREATED)
        val location = postResp.headers.location ?: postResp.headers["Location"]?.firstOrNull()?.let { URI(it) }
        val id = location?.path?.substringAfterLast("/") ?: error("Location non trovata")

        // Complete upload
        val chunk = ByteArray(length.toInt()) { 3 }
        val checksum = sha256Base64(chunk)
        val headersPatch = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", "0")
            add("Content-Type", "application/offset+octet-stream")
            add("Upload-Checksum", "sha256 $checksum")
        }
        val patchResp = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, HttpEntity(chunk, headersPatch), Void::class.java)
        assertThat(patchResp.statusCode).isEqualTo(HttpStatus.NO_CONTENT)

        // retrieve the file detail
        val uploadOpt = uploadRepository.findById(id)
        assertThat(uploadOpt.isPresent).isTrue
        val upload = uploadOpt.get()
        assertThat(upload.fileId).isNotNull
        val fileId = upload.fileId!!

        createId = fileId

        val fileDetailResp = restTemplate.getForEntity("$basePathFile/$fileId", Map::class.java)
        assertThat(fileDetailResp.statusCode).isEqualTo(HttpStatus.OK)
        val body = fileDetailResp.body
        assertThat(body).isNotNull
        assertThat(body!!["id"]).isEqualTo(fileId)
    }

    @Test
    @Order(20)
    fun `get non existing file detail returns 404`() {
        val response = restTemplate.getForEntity("$basePathFile/00000000-0000-0000-0000-000000000000", Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
    }

    @Test
    @Order(21)
    fun `delete non existing file returns 404`() {
        val headers = HttpHeaders().apply { add("Tus-Resumable", TUS_VERSION) }
        val response = restTemplate.exchange("$basePathFile/00000000-0000-0000-0000-000000000000", HttpMethod.DELETE, HttpEntity(null, headers), Void::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
    }

    @Test
    @Order(22)
    fun `delete existing file returns 204`() {
        // create a new upload to have a file in the system
        val length = 128L
        val headersPost = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Length", length.toString())
            add("Upload-Metadata", "filename ZmlsZTMudHh0") // filename file3.txt
        }
        val postResp = restTemplate.postForEntity("$basePathBasic/", HttpEntity(null, headersPost), Map::class.java)
        assertThat(postResp.statusCode).isEqualTo(HttpStatus.CREATED)
        val location = postResp.headers.location ?: postResp.headers["Location"]?.firstOrNull()?.let { URI(it) }
        val id = location?.path?.substringAfterLast("/") ?: error("Location non trovata")
        // Complete upload
        val chunk = ByteArray(length.toInt()) { 4 }
        val checksum = sha256Base64(chunk)
        val headersPatch = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", "0")
            add("Content-Type", "application/offset+octet-stream")
            add("Upload-Checksum", "sha256 $checksum")
        }
        val patchResp = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, HttpEntity(chunk, headersPatch), Void::class.java)
        assertThat(patchResp.statusCode).isEqualTo(HttpStatus.NO_CONTENT)

        // retrieve the file detail
        val uploadOpt = uploadRepository.findById(id)
        assertThat(uploadOpt.isPresent).isTrue
        val upload = uploadOpt.get()
        assertThat(upload.fileId).isNotNull
        val fileId = upload.fileId!!

        val headersDelete = HttpHeaders().apply { add("Tus-Resumable", TUS_VERSION) }
        val deleteResp = restTemplate.exchange("$basePathFile/$fileId", HttpMethod.DELETE, HttpEntity(null, headersDelete), Void::class.java)
        assertThat(deleteResp.statusCode).isEqualTo(HttpStatus.NO_CONTENT)

        // subsequent get should be 404
        val getAfter = restTemplate.getForEntity("$basePathFile/$fileId", Map::class.java)
        assertThat(getAfter.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
    }

    @Test
    @Order(23)
    fun `patch on completed upload returns 409`() {
        // create a new upload to have a file in the system
        val length = 64L
        val headersPost = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Length", length.toString())
        }
        val postResp = restTemplate.postForEntity("$basePathBasic/", HttpEntity(null, headersPost), Map::class.java)
        assertThat(postResp.statusCode).isEqualTo(HttpStatus.CREATED)
        val location = postResp.headers.location ?: postResp.headers["Location"]?.firstOrNull()?.let { URI(it) }
        val id = location?.path?.substringAfterLast("/") ?: error("Location non trovata")
        // Complete upload
        val chunk = ByteArray(length.toInt()) { 5 }
        val checksum = sha256Base64(chunk)
        val headersPatch = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", "0")
            add("Content-Type", "application/offset+octet-stream")
            add("Upload-Checksum", "sha256 $checksum")
        }
        val patchResp = restTemplate.exchange(
            "$basePathBasic/$id",
            HttpMethod.PATCH,
            HttpEntity(chunk, headersPatch),
            Void::class.java
        )
        assertThat(patchResp.statusCode).isEqualTo(HttpStatus.NO_CONTENT)
        // attempt to patch again
        val headersPatch2 = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", length.toString())
            add("Content-Type", "application/offset+octet-stream")
        }
        val patchResp2 = restTemplate.exchange(
            "$basePathBasic/$id",
            HttpMethod.PATCH,
            HttpEntity(chunk, headersPatch2),
            Void::class.java
        )
        assertThat(patchResp2.statusCode).isEqualTo(HttpStatus.CONFLICT)
    }

    @Test
    @Order(24)
    fun `get shares of non existing file return 404`() {
        val response = restTemplate.getForEntity("$basePathFile/00000000-0000-0000-0000-000000000000/shares", Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
    }

    @Test
    @Order(25)
    fun `simulate minio down during patch returns 503`() {
        val length = 128L
        val headersPost = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Length", length.toString())
        }
        val postResp = restTemplate.postForEntity("$basePathBasic/", HttpEntity(null, headersPost), Map::class.java)
        assertThat(postResp.statusCode).isEqualTo(HttpStatus.CREATED)
        val location = postResp.headers.location ?: postResp.headers["Location"]?.firstOrNull()?.let { URI(it) }
        val id = location?.path?.substringAfterLast("/") ?: error("Location non trovata")

        // stop minio to simulate storage failure
        try {
            minio.stop()
        } catch (_: Exception) {
            // ignore if stop not allowed in this environment
        }

        val chunk = ByteArray(64) { 2 }
        val checksum = sha256Base64(chunk)
        val headersPatch = HttpHeaders().apply {
            add("Tus-Resumable", TUS_VERSION)
            add("Upload-Offset", "0")
            add("Content-Type", "application/offset+octet-stream")
            add("Upload-Checksum", "sha256 $checksum")
        }
        val resp = restTemplate.exchange("$basePathBasic/$id", HttpMethod.PATCH, HttpEntity(chunk, headersPatch), String::class.java)
        assertThat(resp.statusCode).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)

        // restart minio for other tests
        try {
            minio.start()
        } catch (_: Exception) {
        }
    }
}