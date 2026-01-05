package it.polito.wa2.aiprocessingservice

import io.mockk.*
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import it.polito.wa2.aiprocessingservice.clients.ServiceAccountTokenProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.http.HttpEntity
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestTemplate

@ExtendWith(MockKExtension::class)
class ServiceAccountTokenProviderTest {

    @MockK
    lateinit var restTemplate: RestTemplate

    private val tokenUri = "http://keycloak/token"

    @BeforeEach
    fun setUp() {
    }

    @Test
    fun `obtains token and caches subsequent calls`() {
        val respBody = mapOf("access_token" to "tok123", "expires_in" to 3600)
        val response: ResponseEntity<Map<*, *>> = ResponseEntity(respBody as Map<*, *>, HttpStatus.OK)
        val slotRequest = slot<Any>()

        every { restTemplate.postForEntity(eq(tokenUri), capture(slotRequest), eq(Map::class.java)) } returns response

        val provider = ServiceAccountTokenProvider(
            restTemplate = restTemplate,
            clientIdFromRegistration = "",
            clientSecretFromRegistration = "",
            keycloakClientId = "kcId",
            keycloakClientSecret = "kcSecret",
            tokenUri = tokenUri
        )

        val t1 = provider.getAccessToken()
        val t2 = provider.getAccessToken()

        assertEquals("tok123", t1)
        assertEquals("tok123", t2)

        verify(exactly = 1) { restTemplate.postForEntity(eq(tokenUri), any(), eq(Map::class.java)) }
        confirmVerified(restTemplate)
    }

    @Test
    fun `throws when no client id or secret configured`() {
        assertThrows(IllegalArgumentException::class.java) {
            ServiceAccountTokenProvider(
                restTemplate = restTemplate,
                clientIdFromRegistration = "",
                clientSecretFromRegistration = "",
                keycloakClientId = "",
                keycloakClientSecret = "",
                tokenUri = tokenUri
            )
        }
    }

    @Test
    fun `throws when token response has no access_token`() {
        val respBody = mapOf("expires_in" to 60)
        val response: ResponseEntity<Map<*, *>> = ResponseEntity(respBody as Map<*, *>, HttpStatus.OK)
        every { restTemplate.postForEntity(eq(tokenUri), any(), eq(Map::class.java)) } returns response

        val provider = ServiceAccountTokenProvider(
            restTemplate = restTemplate,
            clientIdFromRegistration = "",
            clientSecretFromRegistration = "",
            keycloakClientId = "kcId",
            keycloakClientSecret = "kcSecret",
            tokenUri = tokenUri
        )

        assertThrows(RuntimeException::class.java) {
            provider.getAccessToken()
        }

        verify(exactly = 1) { restTemplate.postForEntity(eq(tokenUri), any(), eq(Map::class.java)) }
        confirmVerified(restTemplate)
    }

    @Test
    fun `uses registration values over keycloak and sends them in request body`() {
        val respBody = mapOf("access_token" to "tokReg", "expires_in" to 60)
        val response: ResponseEntity<Map<*, *>> = ResponseEntity(respBody as Map<*, *>, HttpStatus.OK)
        val slotRequest = slot<Any>()

        every { restTemplate.postForEntity(eq(tokenUri), capture(slotRequest), eq(Map::class.java)) } returns response

        val provider = ServiceAccountTokenProvider(
            restTemplate = restTemplate,
            clientIdFromRegistration = "regId",
            clientSecretFromRegistration = "regSecret",
            keycloakClientId = "kcId",
            keycloakClientSecret = "kcSecret",
            tokenUri = tokenUri
        )

        val token = provider.getAccessToken()
        assertEquals("tokReg", token)

        val captured = slotRequest.captured
        val httpEntity = captured as HttpEntity<*>
        @Suppress("UNCHECKED_CAST")
        val body = httpEntity.body as LinkedMultiValueMap<String, String>

        assertEquals(listOf("regId"), body["client_id"])
        assertEquals(listOf("regSecret"), body["client_secret"])

        verify(exactly = 1) { restTemplate.postForEntity(eq(tokenUri), any(), eq(Map::class.java)) }
        confirmVerified(restTemplate)
    }
}
