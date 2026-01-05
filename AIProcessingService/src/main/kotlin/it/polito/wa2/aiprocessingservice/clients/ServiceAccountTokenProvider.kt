package it.polito.wa2.aiprocessingservice.clients

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestTemplate
import java.util.logging.Logger

@Component
class ServiceAccountTokenProvider(
    private val restTemplate: RestTemplate,
    @Value("\${spring.security.oauth2.client.registration.file-service.client-id:}")
    private val clientIdFromRegistration: String,
    @Value("\${spring.security.oauth2.client.registration.file-service.client-secret:}")
    private val clientSecretFromRegistration: String,
    @Value("\${keycloak.client-id:}")
    private val keycloakClientId: String,
    @Value("\${keycloak.client-secret:}")
    private val keycloakClientSecret: String,
    @Value("\${keycloak.token-uri:}")
    private val tokenUri: String
) {
    private val logger = Logger.getLogger(javaClass.name)

    // Determine effective clientId/clientSecret choosing registration properties first, then legacy keycloak.*
    private val clientId: String = when {
        clientIdFromRegistration.isNotBlank() -> clientIdFromRegistration
        keycloakClientId.isNotBlank() -> keycloakClientId
        else -> throw IllegalArgumentException("No client id configured for ServiceAccountTokenProvider")
    }

    private val clientSecret: String = when {
        clientSecretFromRegistration.isNotBlank() -> clientSecretFromRegistration
        keycloakClientSecret.isNotBlank() -> keycloakClientSecret
        else -> throw IllegalArgumentException("No client secret configured for ServiceAccountTokenProvider")
    }

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var expiresAt: Long = 0L

    private val marginMs: Long = 10_000L // 10s safety margin; could be configurable

    fun getAccessToken(): String {
        val now = System.currentTimeMillis()
        if (cachedToken != null && now < expiresAt - marginMs) {
            return cachedToken!!
        }

        synchronized(this) {
            val nowSync = System.currentTimeMillis()
            if (cachedToken != null && nowSync < expiresAt - marginMs) {
                return cachedToken!!
            }

            val headers = HttpHeaders().apply {
                contentType = MediaType.APPLICATION_FORM_URLENCODED
            }

            val body = LinkedMultiValueMap<String, String>().apply {
                add("grant_type", "client_credentials")
                add("client_id", clientId)
                add("client_secret", clientSecret)
            }

            val request = HttpEntity(body, headers)
            val response = restTemplate.postForEntity(tokenUri, request, Map::class.java)
            val respBody = response.body ?: throw RuntimeException("Empty token response from Keycloak")
            val accessToken = respBody["access_token"] as? String ?: throw RuntimeException("No access_token in token response")

            val expiresIn = (respBody["expires_in"] as? Number)?.toLong() ?: 60L
            expiresAt = System.currentTimeMillis() + (expiresIn * 1000L)
            cachedToken = accessToken

            logger.info("Obtained new access token (expires_in=${expiresIn}s), clientId=$clientId")
            return accessToken
        }
    }
}
