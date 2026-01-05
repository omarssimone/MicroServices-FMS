package it.polito.wa2.apigateway.config

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.core.Authentication
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizedClientManager
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler
import org.springframework.security.web.util.matcher.AntPathRequestMatcher
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import org.springframework.web.util.UriComponentsBuilder

@EnableWebSecurity
@Configuration
class SecurityConfig(private val crr: ClientRegistrationRepository) {

    @Bean
    fun authorizedClientRepository(): OAuth2AuthorizedClientRepository {
        return HttpSessionOAuth2AuthorizedClientRepository()
    }

    @Bean
    fun authorizedClientManager(
        clientRegistrationRepository: ClientRegistrationRepository,
        authorizedClientRepository: OAuth2AuthorizedClientRepository
    ): OAuth2AuthorizedClientManager {
        val authorizedClientProvider: OAuth2AuthorizedClientProvider =
            OAuth2AuthorizedClientProviderBuilder.builder()
                .authorizationCode()
                .refreshToken()  // CRITICAL: Enable automatic token refresh
                .build()

        val authorizedClientManager = DefaultOAuth2AuthorizedClientManager(
            clientRegistrationRepository,
            authorizedClientRepository
        )
        authorizedClientManager.setAuthorizedClientProvider(authorizedClientProvider)

        return authorizedClientManager
    }

    //handle RP-initiated logout with automatic redirect (no Keycloak confirmation page)
    fun oidcLogoutSuccessHandler(): LogoutSuccessHandler {
        return LogoutSuccessHandler { request: HttpServletRequest, response: HttpServletResponse, authentication: Authentication? ->
            // Get the OIDC user to extract the ID token
            val oidcUser = authentication?.principal as? OidcUser

            if (oidcUser != null) {
                val idToken = oidcUser.idToken.tokenValue
                val registration = crr.findByRegistrationId("gateway-client")

                if (registration != null) {
                    val issuerUri = registration.providerDetails.issuerUri
                    val endSessionEndpoint = "$issuerUri/protocol/openid-connect/logout"

                    // Build logout URL with id_token_hint and post_logout_redirect_uri
                    val logoutUrl = UriComponentsBuilder
                        .fromUriString(endSessionEndpoint)
                        .queryParam("id_token_hint", idToken)
                        .queryParam("post_logout_redirect_uri", "${request.scheme}://${request.serverName}:${request.serverPort}/ui?logout")
                        .build()
                        .toUriString()

                    // Redirect to Keycloak logout (will auto-redirect back)
                    response.sendRedirect(logoutUrl)
                    return@LogoutSuccessHandler
                }
            }

            // Fallback: just redirect to home
            response.sendRedirect("/")
        }
    }

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val configuration = CorsConfiguration()
        configuration.allowedOrigins = listOf("http://localhost:5173")
        configuration.allowedMethods = listOf("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
        configuration.allowedHeaders = listOf("*")
        configuration.allowCredentials = true
        configuration.maxAge = 3600L

        val source = UrlBasedCorsConfigurationSource()
        source.registerCorsConfiguration("/**", configuration)
        return source
    }

    @Bean
    fun securityFilterChain(httpSecurity: HttpSecurity): SecurityFilterChain {
        return httpSecurity
            .cors { cors ->
                cors.configurationSource(corsConfigurationSource())
            }
            .authorizeHttpRequests { auth ->
                auth.requestMatchers("/", "/ui", "/ui/**", "/assets/**", "/*.js", "/*.css", "/*.ico", "/*.svg", "/*.png", "/vite.svg").permitAll()
                    .requestMatchers("/api/**").authenticated()
                    .anyRequest().authenticated()
            }
            .oauth2Login { oauth2 ->
                oauth2.defaultSuccessUrl("http://localhost:5173/dashboard", true)
                oauth2.authorizedClientRepository(authorizedClientRepository())
            }
            .logout { logout ->
                logout.logoutRequestMatcher(AntPathRequestMatcher("/logout", "GET"))
                logout.logoutSuccessHandler(oidcLogoutSuccessHandler())
            }
            .csrf { csrf ->
                csrf.ignoringRequestMatchers("/logout", "/api/**")
            }
            .build()
    }
}

