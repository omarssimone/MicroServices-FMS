package it.polito.wa2.fileservice.utils

import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt

object SecurityUtils {
    fun getAuthenticatedUserId(): String {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication.principal is Jwt){
            val jwt = authentication.principal as Jwt
            return jwt.subject
        }
        throw AccessDeniedException("User not authenticated")
    }
    fun isAdmin() : Boolean {
        val authentication = SecurityContextHolder.getContext().authentication
        return authentication.authorities.any { it.authority == "ROLE_admin" }
    }

    fun isManager() : Boolean {
        val authentication = SecurityContextHolder.getContext().authentication
        return authentication.authorities.any { it.authority == "ROLE_manager" }
    }
}