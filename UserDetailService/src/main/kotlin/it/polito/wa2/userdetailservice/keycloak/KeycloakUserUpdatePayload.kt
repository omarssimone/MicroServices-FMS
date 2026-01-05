package it.polito.wa2.userdetailservice.keycloak

data class KeycloakUserUpdatePayload(
    val firstName: String? = null,
    val lastName: String? = null,
    val email: String? = null,
    val enabled: Boolean? = null,
    val attributes: Map<String, List<String>>? = null
)
