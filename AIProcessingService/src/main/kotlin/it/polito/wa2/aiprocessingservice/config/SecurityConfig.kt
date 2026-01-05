package it.polito.wa2.aiprocessingservice.config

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

        val authorities = mutableListOf<GrantedAuthority>()

        // 1. Extract roles from realm_access
        val realmAccess = jwt.getClaimAsMap("realm_access")
        logger.info("realm_access claim: $realmAccess")

        if (realmAccess != null && realmAccess.isNotEmpty()) {
            @Suppress("UNCHECKED_CAST")
            val roles = realmAccess["roles"] as? List<String> ?: emptyList()
            logger.info("Roles from realm_access: $roles")
            roles.forEach { role ->
                authorities.add(SimpleGrantedAuthority("ROLE_$role"))
            }
        }

        // 2. Extract roles from resource_access (client roles)
        val resourceAccess = jwt.getClaimAsMap("resource_access")
        logger.info("resource_access claim: $resourceAccess")

        if (resourceAccess != null) {
            resourceAccess.forEach { (clientId, clientAccess) ->
                @Suppress("UNCHECKED_CAST")
                val clientRoles = (clientAccess as? Map<String, Any>)?.get("roles") as? List<String>
                if (clientRoles != null) {
                    logger.info("Roles from client '$clientId': $clientRoles")
                    clientRoles.forEach { role ->
                        authorities.add(SimpleGrantedAuthority("ROLE_${clientId}_$role"))
                    }
                }
            }
        }

        // 3. Add client_id as a role for service accounts
        val azp = jwt.getClaimAsString("azp")
        if (azp != null) {
            logger.info("Adding client_id '$azp' as role")
            authorities.add(SimpleGrantedAuthority("ROLE_$azp"))
        }

        logger.info("Final granted authorities: ${authorities.map { it.authority }}")

        return authorities
    }
}