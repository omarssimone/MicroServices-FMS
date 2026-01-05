package it.polito.wa2.fileservice

import it.polito.wa2.fileservice.config.TestSecurityConfig
import it.polito.wa2.fileservice.services.UploadCleanUpService
import it.polito.wa2.fileservice.services.UploadService
import it.polito.wa2.fileservice.repository.UploadRepository
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.context.annotation.Import
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.containers.GenericContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import java.time.Instant

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["spring.profiles.active=test"]
)
@Import(TestSecurityConfig::class)
@Testcontainers
class TusUploaderServiceApplicationTests {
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
            if (!postgres.isRunning) postgres.start()
            if (!minio.isRunning) minio.start()

            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)

            // Proprietà keycloak per evitare PlaceholderResolutionException
            registry.add("keycloak.base-url") { "http://localhost:8080" }
            registry.add("keycloak.realm") { "test-realm" }
            registry.add("keycloak.client-id") { "test-client" }
            registry.add("keycloak.client-secret") { "test-secret" }
            registry.add("keycloak.token-uri") { "http://localhost:8080/realms/test-realm/protocol/openid-connect/token" }

            registry.add("minio.url") { "http://${minio.host}:${minio.getMappedPort(9000)}" }
            registry.add("minio.access-key") { "minio" }
            registry.add("minio.secret-key") { "minio123" }
            registry.add("minio.bucket") { "uploads" }
        }
    }

    @Autowired
    private lateinit var uploadService: UploadService

    @Autowired
    private lateinit var uploadCleanUpService: UploadCleanUpService

    @Autowired
    private lateinit var restTemplate: TestRestTemplate

    @Autowired
    private lateinit var uploadRepository: UploadRepository

    @Test
    fun `simulate expiration and verify 410 Gone`() {
        val upload = uploadService.createUpload(uploadLength = 100, metadataHeader = null)

        // set expiration in the past and persist the change so cleanup finds it
        upload.expiresAt = Instant.now().minusSeconds(60)
        uploadRepository.save(upload)

        uploadCleanUpService.cleanupNow()

        val headers = HttpHeaders()
        headers.add("Tus-Resumable", "1.0.0")
        val request = HttpEntity<Void>(headers)
        val response = restTemplate.exchange("/uploads/${upload.id}", HttpMethod.HEAD, request, Void::class.java)

        assert(response.statusCode === HttpStatus.GONE) {
            "Expected 410 Gone, got {response.statusCode}"
        }
    }
}
