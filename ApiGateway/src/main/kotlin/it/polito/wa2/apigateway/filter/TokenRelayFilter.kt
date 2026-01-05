package it.polito.wa2.apigateway.filter

import org.slf4j.LoggerFactory
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.stereotype.Component
import org.springframework.web.servlet.function.HandlerFilterFunction
import org.springframework.web.servlet.function.HandlerFunction
import org.springframework.web.servlet.function.ServerRequest
import org.springframework.web.servlet.function.ServerResponse
import java.time.Instant

@Component
class TokenRelayFilter(
    private val authorizedClientManager: OAuth2AuthorizedClientManager
) : HandlerFilterFunction<ServerResponse, ServerResponse> {

    private val logger = LoggerFactory.getLogger(TokenRelayFilter::class.java)

    override fun filter(request: ServerRequest, next: HandlerFunction<ServerResponse>): ServerResponse {
        val authentication = SecurityContextHolder.getContext().authentication

        logger.info("=== TokenRelayFilter - Processing request to: ${request.uri()} ===")
        logger.info("Authentication type: ${authentication?.javaClass?.simpleName}")
        logger.info("Is authenticated: ${authentication?.isAuthenticated}")

        if (authentication is OAuth2AuthenticationToken) {
            logger.info("OAuth2 Authentication found - Client Registration ID: ${authentication.authorizedClientRegistrationId}")
            logger.info("Principal name: ${authentication.name}")

            // Build authorize request
            val authorizeRequest = OAuth2AuthorizeRequest
                .withClientRegistrationId(authentication.authorizedClientRegistrationId)
                .principal(authentication)
                .attribute("jakarta.servlet.http.HttpServletRequest", request.servletRequest())
                .attribute("jakarta.servlet.http.HttpServletResponse", request.servletRequest().getAttribute("jakarta.servlet.http.HttpServletResponse"))
                .build()

            // This will automatically refresh the token if expired
            val authorizedClient: OAuth2AuthorizedClient? = authorizedClientManager.authorize(authorizeRequest)

            if (authorizedClient != null) {
                val token = authorizedClient.accessToken.tokenValue
                val expiresAt = authorizedClient.accessToken.expiresAt
                val now = Instant.now()

                logger.info("✓ Authorized client found - Access token present: ${token.take(20)}...")
                logger.info("Token expires at: $expiresAt")
                logger.info("Current time: $now")

                if (expiresAt != null && expiresAt.isBefore(now)) {
                    logger.error("✗ Token is EXPIRED! This should not happen - refresh failed")
                } else {
                    logger.info("✓ Token is still valid")
                }

                val modifiedRequest = ServerRequest.from(request)
                    .header("Authorization", "Bearer $token")
                    .build()
                logger.info("✓ Adding Authorization header to proxied request")
                return next.handle(modifiedRequest)
            } else {
                logger.error("✗ Authorized client NOT found or could not be refreshed!")
                logger.error("This means the OAuth2 login succeeded but the client was not saved or refresh failed")
            }
        } else {
            logger.warn("✗ Authentication is not OAuth2AuthenticationToken, cannot relay token")
        }

        logger.warn("Proceeding WITHOUT Authorization header")
        return next.handle(request)
    }
}

