package it.polito.wa2.userdetailservice.dtos

import it.polito.wa2.userdetailservice.entities.Role

/**
 * DTO for updating an existing User.
 * All fields are optional, allowing partial updates.
 */
data class UpdateUserDTO(
    val fullName: String?,
    val email: String?,
    val password: String?,
    val organization: String?,
    val role: Role?,
    val department: String?,
    val storageQuota: Long?,
    val notes: String?
)