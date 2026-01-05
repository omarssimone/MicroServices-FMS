package it.polito.wa2.apigateway

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.test.context.ActiveProfiles

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class M2MAuthE2ETests @Autowired constructor(
    val restTemplate: TestRestTemplate
) {

    // ========== MACHINE-TO-MACHINE E2E TESTS ==========

    @Test
    fun `FileService cannot call UserDetailService without client credentials token - E2E`() {
        // emulates call from FileService to UserDetailService without tokeb
        val response = restTemplate.exchange(
            "/api/users/123",
            HttpMethod.GET,
            null,
            String::class.java
        )

        // check that is rejected
        assert(response.statusCode == HttpStatus.UNAUTHORIZED || response.statusCode == HttpStatus.FOUND) {
            "Expected 401 or 302, got ${response.statusCode}"
        }
    }

    @Test
    fun `FileService cannot call UserDetailService with invalid token - E2E`() {
        // call with invalid token
        val headers = HttpHeaders()
        headers.set("Authorization", "Bearer invalid-token-12345")

        val response = restTemplate.exchange(
            "/api/users/123",
            HttpMethod.GET,
            HttpEntity<Void>(headers),
            String::class.java
        )

        // check that is rejected
        assert(response.statusCode == HttpStatus.UNAUTHORIZED || response.statusCode == HttpStatus.FOUND) {
            "Expected 401 or 302, got ${response.statusCode}"
        }
    }

    @Test
    fun `M2M call without Authorization header is rejected - E2E`() {
        val response = restTemplate.getForEntity(
            "/api/users/search?email=test@example.com",
            String::class.java
        )

        assert(response.statusCode == HttpStatus.UNAUTHORIZED || response.statusCode == HttpStatus.FOUND) {
            "Expected 401 or 302, got ${response.statusCode}"
        }
    }

    @Test
    fun `M2M call with malformed Authorization header is rejected - E2E`() {
        val headers = HttpHeaders()
        headers.set("Authorization", "malformed-token")

        val response = restTemplate.exchange(
            "/api/users/123",
            HttpMethod.GET,
            HttpEntity<Void>(headers),
            String::class.java
        )

        assert(response.statusCode == HttpStatus.UNAUTHORIZED || response.statusCode == HttpStatus.FOUND) {
            "Expected 401 or 302, got ${response.statusCode}"
        }
    }

    @Test
    fun `M2M call with empty Authorization header is rejected - E2E`() {
        val headers = HttpHeaders()
        headers.set("Authorization", "") // empty

        val response = restTemplate.exchange(
            "/api/users/123",
            HttpMethod.GET,
            HttpEntity<Void>(headers),
            String::class.java
        )

        assert(response.statusCode == HttpStatus.UNAUTHORIZED || response.statusCode == HttpStatus.FOUND) {
            "Expected 401 or 302, got ${response.statusCode}"
        }
    }
}