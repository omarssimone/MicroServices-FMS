package it.polito.wa2.userdetailservice

import it.polito.wa2.userdetailservice.config.TestSecurityConfig
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.*
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.springframework.core.annotation.Order

@ActiveProfiles("e2e")
@Testcontainers
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    classes = [UserDetailServiceApplication::class, TestSecurityConfig::class]
)
@TestMethodOrder(OrderAnnotation::class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UserE2ETests {

    companion object {
        @Container
        val postgres = PostgreSQLContainer("postgres:15-alpine")
            .apply {
                withDatabaseName("testdb")
                withUsername("test_user")
                withPassword("test_pass")
            }

        @JvmStatic
        @DynamicPropertySource
        fun overrideProps(registry: DynamicPropertyRegistry) {
            if (!postgres.isRunning) {
                postgres.start()
            }
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
            registry.add("spring.flyway.enabled") { true }
        }
    }

    var createdId: String? = null

    @LocalServerPort
    private var port: Int = 0

    @Autowired
    lateinit var restTemplate: TestRestTemplate

    private val basePath get() = "http://localhost:$port/api/v1/users"

    @Test
    @Order(1)
    fun `create user should return 201`() {
        val body = mapOf(
            "fullName" to "Mario Rossi",
            "email" to "mario.rossi.e2e@polito.it",
            "organization" to "Politecnico di Torino",
            "role" to "EDITOR"
        )
        val headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        val response = restTemplate.postForEntity(basePath, HttpEntity(body, headers), Map::class.java)

        println("=== TEST #1 DEBUG ===")
        println("Status Code: ${response.statusCode}")
        println("Response Body: ${response.body}")
        println("Headers: ${response.headers}")

        assertThat(response.statusCode).isEqualTo(HttpStatus.CREATED)
        val id = (response.body?.get("id") as? String)
        assertThat(id).isNotNull

        createdId = id
        println("createdId salvato: $createdId")
        println("===================")
    }

    @Test
    @Order(2)
    fun `get created user should return 200 and correct email`() {
        println("=== TEST #2 - createdId all'inizio: $createdId ===")
        assertThat(createdId).isNotNull
        val id = createdId!!
        val response = restTemplate.getForEntity("$basePath/$id", Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        assertThat(response.body?.get("email")).isEqualTo("mario.rossi.e2e@polito.it")
    }

    @Test
    @Order(3)
    fun `update user and preserve untouched fields`() {
        // Crea un utente specifico per questo test
        val createBody = mapOf(
            "fullName" to "User For Update",
            "email" to "user.update.test@polito.it",
            "organization" to "Politecnico di Torino",
            "role" to "EDITOR"
        )
        val createHeaders = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        val createResponse = restTemplate.postForEntity(basePath, HttpEntity(createBody, createHeaders), Map::class.java)
        assertThat(createResponse.statusCode).isEqualTo(HttpStatus.CREATED)
        val id = (createResponse.body?.get("id") as? String)
        assertThat(id).isNotNull

        val update = mapOf("fullName" to "User For Update Modified", "role" to "ADMIN")
        val headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }

        val updateResponse = restTemplate.exchange(
            "$basePath/$id",
            HttpMethod.PUT,
            HttpEntity(update, headers),
            Map::class.java
        )
        assertThat(updateResponse.statusCode).isEqualTo(HttpStatus.OK)

        val response = restTemplate.getForEntity("$basePath/$id", Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        assertThat(response.body?.get("fullName")).isEqualTo("User For Update Modified")
        assertThat(response.body?.get("email")).isEqualTo("user.update.test@polito.it")
    }

    @Test
    @Order(4)
    fun `delete user should return 204 and subsequent get 404`() {
        val createBody = mapOf(
            "fullName" to "User For Delete",
            "email" to "user.delete.test@polito.it",
            "organization" to "Politecnico di Torino",
            "role" to "VIEWER"
        )
        val createHeaders = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        val createResponse = restTemplate.postForEntity(basePath, HttpEntity(createBody, createHeaders), Map::class.java)
        assertThat(createResponse.statusCode).isEqualTo(HttpStatus.CREATED)
        val id = (createResponse.body?.get("id") as? String)
        assertThat(id).isNotNull

        val deleteResponse = restTemplate.exchange("$basePath/$id", HttpMethod.DELETE, HttpEntity.EMPTY, Void::class.java)
        assertThat(deleteResponse.statusCode).isEqualTo(HttpStatus.NO_CONTENT)

        val response = restTemplate.getForEntity("$basePath/$id", Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
    }

    @Test
    @Order(5)
    fun `get non existing user should return 404`() {
        val response = restTemplate.getForEntity("$basePath/00000000-0000-0000-0000-000000000000", Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
    }

    @Test
    @Order(6)
    fun `create user with existing email should return 409`() {
        val body = mapOf(
            "fullName" to "Luigi Bianchi",
            "email" to "email1@email.com",
            "organization" to "Organization 1",
            "role" to "VIEWER"
        )
        var headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        var response1 = restTemplate.postForEntity(basePath, HttpEntity(body, headers), Map::class.java)
        assertThat(response1.statusCode).isEqualTo(HttpStatus.CREATED)

        val body2 = mapOf(
            "fullName" to "Giovanni Verdi",
            "email" to "email1@email.com",
            "organization" to "Organization 2",
            "role" to "EDITOR"
        )

        headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        response1 = restTemplate.postForEntity(basePath, HttpEntity(body, headers), Map::class.java)
        assertThat(response1.statusCode).isEqualTo(HttpStatus.CONFLICT)
    }

    @Test
    @Order(7)
    fun `update user email to existing email should return 409`() {
        val body1 = mapOf(
            "fullName" to "Anna Neri",
            "email" to "email@email.com",
            "organization" to "Organization A",
            "role" to "VIEWER"
        )
        val headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        val response1 = restTemplate.postForEntity(basePath, HttpEntity(body1, headers),Map::class.java)
        assertThat(response1.statusCode).isEqualTo(HttpStatus.CREATED)
        val id1 = (response1.body?.get("id") as? String)
        assertThat(id1).isNotNull

        val body2 = mapOf(
            "fullName" to "Anna Gialli",
            "email" to "email2@email.com",
            "organization" to "Organization A",
            "role" to "VIEWER"
        )
        val headers2 = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        val response2 = restTemplate.postForEntity(basePath, HttpEntity(body2, headers2),Map::class.java)
        assertThat(response2.statusCode).isEqualTo(HttpStatus.CREATED)
        val id2 = (response2.body?.get("id") as? String)
        assertThat(id1).isNotNull

        val update = mapOf("email" to "email@email.com")
        val headersUpdate = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        val updateResponse = restTemplate.exchange("$basePath/$id2", HttpMethod.PUT, HttpEntity(update, headersUpdate), Map::class.java)
        assertThat(updateResponse.statusCode).isEqualTo(HttpStatus.CONFLICT)
    }

    @Test
    @Order(8)
    fun `create user with invalid email should return 400`() {
        val body = mapOf(
            "fullName" to "Invalid Email User",
            "email" to "invalid-email-format",
            "organization" to "Some Organization",
            "role" to "VIEWER"
        )
        val headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        val response = restTemplate.postForEntity(basePath, HttpEntity(body, headers), Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.BAD_REQUEST)
    }

    @Test
    @Order(9)
    fun `update non existing user should return 404`() {
        val update = mapOf("fullName" to "Non Existing User")
        val headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        val response = restTemplate.exchange(
            "$basePath/00000000-0000-0000-0000-000000000000",
            HttpMethod.PUT,
            HttpEntity(update, headers),
            Map::class.java
        )
        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
    }

    @Test
    @Order(10)
    fun `get all users`() {
        val body = mapOf(
            "fullName" to "User For List",
            "email" to "emailexample@email.com",
            "organization" to "Org List",
            "role" to "VIEWER"
        )
        val headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        restTemplate.postForEntity(basePath, HttpEntity(body, headers), Map::class.java)

        val response = restTemplate.getForEntity(basePath, Map::class.java)
        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        val content = (response.body?.get("content") as? List<*>) ?: response.body as? List<*>
        assertThat(content).isNotNull
        assertThat(content!!.size).isGreaterThanOrEqualTo(1)
    }
}