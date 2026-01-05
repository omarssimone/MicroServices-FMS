package it.polito.wa2.fileservice.clients

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestTemplate
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.ParameterizedTypeReference
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.web.client.HttpClientErrorException

data class UserResponseDTO(
    val id: String,
    val department: String?,
    val email: String?
)

// Helper class to map the Page<UserDTO> response structure
data class PagedUserResponse(
    val content: List<UserResponseDTO>,
    val totalElements: Long,
    val totalPages: Int,
    val size: Int,
    val number: Int
)

@Component
class UserServiceClient(
    private val restTemplate: RestTemplate,
    private val serviceAccountTokenProvider: ServiceAccountTokenProvider,
    @Value("\${user.service.url:http://localhost:8081}")
    private val userServiceUrl: String
) {

    val logger = LoggerFactory.getLogger(javaClass)

    private fun getHeaders(): HttpHeaders {
        val token = serviceAccountTokenProvider.getAccessToken()
        return HttpHeaders().apply {
            setBearerAuth(token)
        }
    }

    fun getUserDepartment(userId: String): String? {
        return try {
            val url = "$userServiceUrl/api/v1/users/internal/$userId/department"
            val entity = HttpEntity<Unit>(getHeaders())
            val response = restTemplate.exchange(url, HttpMethod.GET, entity, String::class.java)
            response.body
        } catch (e: Exception) {
            logger.error("Error fetching user department for $userId: ${e.message}")
            null
        }
    }

    fun getUsersInDepartment(department: String): List<String> {
        return try {
            // We request a large page size to get all users in the department (simplification for lab)
            val url = "$userServiceUrl/api/v1/users?department={department}&size=1000"
            val entity = HttpEntity<Unit>(getHeaders())
            
            // Use the PagedUserResponse helper class to deserialize the Page<UserDTO> JSON
            val response = restTemplate.exchange(url, HttpMethod.GET, entity, PagedUserResponse::class.java, department)
            
            // Extract IDs from the content list
            response.body?.content?.map { it.id } ?: emptyList()
        } catch (e: Exception) {
            logger.error("Error fetching users for department $department: ${e.message}")
            emptyList()
        }
    }

    fun userExists(userId: String): Boolean {
        return try {
            val url = "$userServiceUrl/api/v1/users/$userId"
            val entity = HttpEntity<Unit>(getHeaders())
            restTemplate.exchange(url, HttpMethod.GET, entity, String::class.java)
            true
        } catch (e: HttpClientErrorException.NotFound) {
            false
        }
    }

    /**
     * Find user ID by email address
     * Returns the user ID if found, null otherwise
     */
    fun getUserIdByEmail(email: String): String? {
        return try {
            // First, try to get all users and find by email
            // This is a simplified approach - in production you'd have a dedicated endpoint
            val url = "$userServiceUrl/api/v1/users?size=1000"
            val entity = HttpEntity<Unit>(getHeaders())
            val response = restTemplate.exchange(url, HttpMethod.GET, entity, PagedUserResponse::class.java)

            response.body?.content?.find { it.email == email }?.id
        } catch (e: Exception) {
            logger.error("Error fetching user by email $email: ${e.message}")
            null
        }
    }

    fun getUserFullName(userId: String): String? {
        return try {
            val url = "$userServiceUrl/api/v1/users/$userId"
            val entity = HttpEntity<Unit>(getHeaders())
            val response = restTemplate.exchange(url, HttpMethod.GET, entity, Map::class.java)
            val body = response.body as? Map<String, Any>
            body?.get("fullName") as? String
        } catch (e: Exception) {
            logger.warn("Could not fetch fullName for user $userId: ${e.message}")
            null
        }
    }
}
