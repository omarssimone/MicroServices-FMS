package it.polito.wa2.userdetailservice.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component

@Component
@ConfigurationProperties(prefix = "keycloak")
data class KeycloakProperties(
    var serverUrl: String = "",
    var realm: String = "",
    var clientId: String = "",
    var clientSecret: String = ""
)
