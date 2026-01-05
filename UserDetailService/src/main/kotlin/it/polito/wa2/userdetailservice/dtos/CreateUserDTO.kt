package it.polito.wa2.userdetailservice.dtos

import it.polito.wa2.userdetailservice.entities.Role
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.util.UUID

/**
 * DTO for creating a new User.
 * Includes validation rules.
 */
data class CreateUserDTO(
    val id: String? = null,
    @field:NotBlank(message = "Full name cannot be blank")
    @field:Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters")
    val fullName: String,

    @field:NotBlank(message = "Email cannot be blank")
    @field:Email(message = "Email should be valid")
    val email: String,

    @field:NotBlank(message = "Password cannot be blank")
    @field:Size(min = 8, message = "Password must be at least 8 characters long")
    val password: String,

    @field:NotBlank(message = "Organization cannot be blank")
    val organization: String,

    @field:NotNull(message = "Role cannot be null")
    val role: Role,

    // Optional fields
    val department: String?,
    val storageQuota: Long?,
    val notes: String?
)