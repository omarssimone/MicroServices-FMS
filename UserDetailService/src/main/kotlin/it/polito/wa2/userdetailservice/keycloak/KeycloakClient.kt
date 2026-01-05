package it.polito.wa2.userdetailservice.keycloak

import it.polito.wa2.userdetailservice.config.KeycloakProperties
import org.slf4j.LoggerFactory
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.reactive.function.BodyInserters
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import java.util.UUID

@Component
class KeycloakClient(private val props: KeycloakProperties) {

    private val logger = LoggerFactory.getLogger(javaClass)
    private val webClient: WebClient = WebClient.builder().baseUrl(props.serverUrl).build()
    init {
        logger.info("KeycloakClient initialized with serverUrl=${props.serverUrl}, realm=${props.realm}, clientId=${props.clientId}")
    }
    private val tokenUri = "/realms/${props.realm}/protocol/openid-connect/token"
    private val adminBase = "/admin/realms/${props.realm}"

    private fun obtainAdminToken(): String {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("grant_type", "client_credentials")
            add("client_id", props.clientId)
            add("client_secret", props.clientSecret)
        }

        val resp = webClient.post()
            .uri(tokenUri)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(BodyInserters.fromFormData(form))
            .retrieve()
            .onStatus({ it.isError }) { r ->
                r.bodyToMono(String::class.java).map {
                    RuntimeException("Token error ${r.statusCode()}: $it")
                }
            }
            .bodyToMono(Map::class.java)
            .block() ?: throw RuntimeException("Keycloak token request failed")

        return resp["access_token"] as? String ?: throw RuntimeException("No access_token from Keycloak")
    }

    fun findUserIdByEmail(email: String): String? {
        val token = obtainAdminToken()
        val users = webClient.get()
            .uri { it.path("$adminBase/users").queryParam("email", email).build() }
            .headers { h -> h.setBearerAuth(token) }
            .retrieve()
            .bodyToMono(List::class.java)
            .block() ?: return null
        if (users.isEmpty()) return null
        val first = users.first() as Map<*, *>
        return first["id"] as? String
    }

    private fun sanitizeAttributes(raw: Map<String, Any>?): Map<String, List<String>>? {
        if (raw == null) return null
        val mapped = raw.mapNotNull { (k, v) ->
            val list = when (v) {
                is String -> listOf(v).filter { it.isNotBlank() }
                is Collection<*> -> v.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }
                else -> listOfNotNull(v?.toString()?.takeIf { it.isNotBlank() })
            }
            if (list.isEmpty()) null else k to list
        }.toMap()
        return if (mapped.isEmpty()) null else mapped
    }

    fun createUser(email: String, firstName: String?, lastName: String?, attributes: Map<String, Any>? = null, password: String?): String {
        if (email.isBlank()) throw RuntimeException("Email is required for Keycloak user creation")

        val token = obtainAdminToken()

        val payload = mutableMapOf<String, Any>(
            "username" to email,
            "email" to email,
            "enabled" to true
        )
        firstName?.takeIf { it.isNotBlank() }?.let { payload["firstName"] = it }
        lastName?.takeIf { it.isNotBlank() }?.let { payload["lastName"] = it }

        sanitizeAttributes(attributes)?.let { payload["attributes"] = it }

        val respId = webClient.post()
            .uri("$adminBase/users")
            .headers { h -> h.setBearerAuth(token) }
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(payload)
            .exchangeToMono { clientResponse ->
                val status = clientResponse.statusCode()
                if (status.is2xxSuccessful || status.value() == 201) {
                    val location = clientResponse.headers().asHttpHeaders().location
                    Mono.justOrEmpty(location?.path?.split("/")?.last())
                } else {
                    clientResponse.bodyToMono(String::class.java)
                        .flatMap { body ->
                            logger.error("Keycloak create user failed: status={}, body={}", status, body)
                            Mono.error(RuntimeException("Keycloak create user error ${status.value()}: $body"))
                        }
                }
            }
            .block()

        val userId: String = respId ?: throw RuntimeException("Failed to create user in Keycloak; no id returned")

        if (!password.isNullOrBlank()) {
            setPassword(userId, password)
        }

        return userId
    }

    fun updateUser(keycloakId: String, email: String, firstName: String?, lastName: String?, attributes: Map<String, Any>? = null) {
        val token = obtainAdminToken()
        val payload = mutableMapOf<String, Any>()
        payload["email"] = email
        payload["enabled"] = true
        firstName?.let { payload["firstName"] = it }
        lastName?.let { payload["lastName"] = it }
        attributes?.let { payload["attributes"] = it }

        val kcId = UUID.fromString(keycloakId) // Validate UUID format

        webClient.put()
            .uri("$adminBase/users/$keycloakId")
            .headers { h -> h.setBearerAuth(token) }
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(payload)
            .retrieve()
            .onStatus({ it.isError }) { r ->
                r.bodyToMono(String::class.java).map {
                    RuntimeException("Keycloak update error ${r.statusCode()}: $it")
                }
            }
            .toBodilessEntity()
            .block()
    }

    fun setPassword(keycloakId: String, newPassword: String, temporary: Boolean = false) {
        val token = obtainAdminToken()
        val payload = mapOf(
            "type" to "password",
            "temporary" to temporary,
            "value" to newPassword
        )
        webClient.put()
            .uri("$adminBase/users/$keycloakId/reset-password")
            .headers { h -> h.setBearerAuth(token) }
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(payload)
            .retrieve()
            .bodyToMono(Void::class.java)
            .block()
    }

    fun deleteUser(keycloakId: String) {
        val token = obtainAdminToken()
        webClient.delete()
            .uri("$adminBase/users/$keycloakId")
            .headers { h -> h.setBearerAuth(token) }
            .retrieve()
            .bodyToMono(Void::class.java)
            .block()
    }
}