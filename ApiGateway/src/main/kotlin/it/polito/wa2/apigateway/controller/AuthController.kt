package it.polito.wa2.apigateway.controller

import org.slf4j.LoggerFactory
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/auth")
class AuthController {

    private val logger = LoggerFactory.getLogger(AuthController::class.java)

    @GetMapping("/userinfo")
    fun getUserInfo(@AuthenticationPrincipal principal: OidcUser?): Map<String, Any> {
        if (principal == null) {
            throw RuntimeException("User not authenticated")
        }

        logger.info("=== getUserInfo called for: ${principal.preferredUsername} ===")
        logger.info("ID Token claims available: ${principal.claims.keys}")

        // Log all claims for debugging
        principal.claims.forEach { (key, value) ->
            logger.info("  Claim '$key': $value")
        }

        var roles = emptyList<String>()

        try {
            val realmAccess = principal.getClaim<Map<String, Any>>("realm_access")
            logger.info("realm_access claim: $realmAccess")
            if (realmAccess != null) {
                @Suppress("UNCHECKED_CAST")
                roles = (realmAccess["roles"] as? List<String>) ?: emptyList()
                logger.info("Roles extracted: $roles")
            } else {
                logger.warn("✗ realm_access is NULL in ID token!")
            }
        } catch (e: Exception) {
            logger.error("Error extracting roles", e)
        }

        val ignoredRoles = setOf("offline_access", "uma_authorization")

        val cleanRoles = roles.filter { role ->
            !ignoredRoles.contains(role) &&
                    !role.startsWith("default-roles")
        }

        logger.info("Clean roles to return: $cleanRoles")

        val userInfo = mapOf(
            "username" to (principal.preferredUsername ?: principal.email ?: "unknown"),
            "email" to (principal.email ?: ""),
            "name" to (principal.fullName ?: principal.givenName ?: ""),
            "roles" to cleanRoles,
            "sub" to principal.subject
        )
        return userInfo
    }
}

