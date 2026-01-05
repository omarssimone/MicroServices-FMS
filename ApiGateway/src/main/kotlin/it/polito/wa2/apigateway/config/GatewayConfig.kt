package it.polito.wa2.apigateway.config

import it.polito.wa2.apigateway.filter.TokenRelayFilter
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.function.RouterFunction
import org.springframework.web.servlet.function.ServerResponse
import org.springframework.web.servlet.function.HandlerFilterFunction
import org.springframework.web.servlet.function.ServerRequest
import org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route
import org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http
import org.springframework.cloud.gateway.server.mvc.predicate.GatewayRequestPredicates.path

@Configuration
class GatewayConfig(private val tokenRelayFilter: TokenRelayFilter) {

    @Value("\${backend.file-service-url}")
    private lateinit var fileServiceUrl: String

    @Value("\${backend.user-service-url}")
    private lateinit var userServiceUrl: String

    private fun pathRewriteFilter(from: String, to: String): HandlerFilterFunction<ServerResponse, ServerResponse> {
        return HandlerFilterFunction { request, next ->
            val originalPath = request.path()
            val newPath = originalPath.replace(Regex(from), to)

            if (newPath != originalPath) {
                val modifiedRequest = ServerRequest.from(request)
                    .uri(request.uri().resolve(newPath))
                    .build()
                next.handle(modifiedRequest)
            } else {
                next.handle(request)
            }
        }
    }

    @Bean
    fun fileServiceRoute(): RouterFunction<ServerResponse> {
        return route("file-service")
            .route(path("/api/files/**"), http(fileServiceUrl))
            .filter(pathRewriteFilter("^/api/files", "/api/v1/files"))
            .filter(tokenRelayFilter)
            .build()
    }

    @Bean
    fun uploadServiceRoute(): RouterFunction<ServerResponse> {
        return route("upload-service")
            .route(path("/api/uploads/**"), http(fileServiceUrl))
            .filter(pathRewriteFilter("^/api/uploads", "/uploads"))
            .filter(tokenRelayFilter)
            .build()
    }

    @Bean
    fun userServiceRoute(): RouterFunction<ServerResponse> {
        return route("user-service")
            .route(path("/api/users/**"), http(userServiceUrl))
            .filter(pathRewriteFilter("^/api/users", "/api/v1/users"))
            .filter(tokenRelayFilter)
            .build()
    }
}

