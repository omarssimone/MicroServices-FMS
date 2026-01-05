package it.polito.wa2.userdetailservice.dtos

import it.polito.wa2.userdetailservice.entities.Role
import java.time.Instant
import java.util.UUID

/**
 * Data Transfer Object for exposing User details.
 * This is returned by the API.
 */
data class UserDTO(
    val id: UUID,
    val fullName: String,
    val email: String,
    val organization: String,
    val role: Role,
    val department: String?,
    val storageQuota: Long?,
    val notes: String?,
    val createdAt: Instant,
    val updatedAt: Instant
)