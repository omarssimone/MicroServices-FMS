package it.polito.wa2.fileservice.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.core.convert.converter.Converter
import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter
import org.springframework.security.web.SecurityFilterChain

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
@Profile("!test")
class SecurityConfig {

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .cors { }
            .sessionManagement {
                it.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            }
            .authorizeHttpRequests { auth ->
                auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                auth.anyRequest().authenticated()
            }
            .oauth2ResourceServer { oauth2 ->
                oauth2.jwt { jwt ->
                    jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())
                }
            }

        return http.build()
    }

    private fun jwtAuthenticationConverter(): Converter<Jwt, AbstractAuthenticationToken> {
        val jwtConverter = JwtAuthenticationConverter()
        jwtConverter.setJwtGrantedAuthoritiesConverter(KeycloakRealmRoleConverter())
        return jwtConverter
    }
}

class KeycloakRealmRoleConverter : Converter<Jwt, Collection<GrantedAuthority>> {
    private val logger = org.slf4j.LoggerFactory.getLogger(javaClass)

    override fun convert(jwt: Jwt): Collection<GrantedAuthority> {
        logger.info("=== Converting JWT to authorities ===")
        logger.info("JWT Subject: ${jwt.subject}")
        logger.info("JWT Claims: ${jwt.claims.keys}")

        val realmAccess = jwt.getClaimAsMap("realm_access")
        logger.info("realm_access claim: $realmAccess")

        if (realmAccess == null || realmAccess.isEmpty()) {
            logger.warn("No realm_access found in JWT")
            return emptyList()
        }

        @Suppress("UNCHECKED_CAST")
        val roles = realmAccess["roles"] as? List<String> ?: return emptyList()

        logger.info("Roles from JWT: $roles")

        val authorities = roles.map { role -> SimpleGrantedAuthority("ROLE_$role") }
        logger.info("Granted authorities: ${authorities.map { it.authority }}")

        return authorities
    }
}