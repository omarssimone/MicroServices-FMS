package it.polito.wa2.userdetailservice.services

import it.polito.wa2.userdetailservice.dtos.CreateUserDTO
import it.polito.wa2.userdetailservice.dtos.UpdateUserDTO
import it.polito.wa2.userdetailservice.dtos.UserDTO
import it.polito.wa2.userdetailservice.entities.Role
import it.polito.wa2.userdetailservice.exceptions.EmailAlreadyExistsException
import it.polito.wa2.userdetailservice.exceptions.UserException
import it.polito.wa2.userdetailservice.exceptions.UserNotFoundException
import it.polito.wa2.userdetailservice.keycloak.KeycloakClient
import it.polito.wa2.userdetailservice.repositories.UserRepository
import it.polito.wa2.userdetailservice.toDTO
import it.polito.wa2.userdetailservice.toEntity
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
@Transactional // All public methods will be transactional by default
class UserServiceImpl(
    // Spring Boot injects the repository via the constructor
    private val userRepository: UserRepository,
    private val kc: KeycloakClient
) : UserService {

    @Transactional(readOnly = true) // Optimize for read-only operation
    override fun getAll(pageable: Pageable): Page<UserDTO> {
        // Find all users, map each one to its DTO, and return the list
        return userRepository.findAll(pageable).map { it.toDTO() }
    }

    @Transactional(readOnly = true)
    override fun getAllByDepartment(department: String, pageable: Pageable): Page<UserDTO> {
        // Find users by department, map each one to its DTO, and return the list
        return userRepository.findByDepartment(department, pageable).map { it.toDTO() }
    }

    @Transactional(readOnly = true)
    override fun getById(id: UUID): UserDTO {
        // Find user by ID.
        // .orElseThrow() executes if the Optional is empty.
        val user = userRepository.findById(id)
            .orElseThrow { UserNotFoundException(id) }
        return user.toDTO()
    }

    override fun createUser(dto: CreateUserDTO): UserDTO {
        if (userRepository.existsByEmail(dto.email))
            throw EmailAlreadyExistsException(dto.email)
        // Convert DTO to entity, save it, and return the DTO of the saved entity

        val firstName = dto.fullName?.split(" ")?.firstOrNull()
        val lastName = dto.fullName
            ?.split(" ")
            ?.drop(1)
            ?.joinToString(" ")
            ?.ifEmpty { null }

        // create user in Keycloak (returns Keycloak id as String), but don't mix it with JPA UUID
        val id = kc.createUser(dto.email, firstName, lastName, mapOf("organization" to (dto.organization ?: "")), dto.password)

        var user = dto.toEntity()
        user.id = id.let { UUID.fromString(it) } // convert Keycloak id (String) to JPA UUID;
        val savedUser = userRepository.save(user)
        return savedUser.toDTO()
    }

    override fun updateUser(id: UUID, dto: UpdateUserDTO): UserDTO {
        // First, check if the user exists
        val user = userRepository.findById(id)
            .orElseThrow { UserNotFoundException(id) }

        if (dto.email != null && dto.email != user.email) {
            val exists = userRepository.existsByEmail(dto.email)
            if (exists) throw EmailAlreadyExistsException(dto.email)
        }

        // get Keycloak id by email (Keycloak id is a String) — do not use JPA UUID here
        val kcId = kc.findUserIdByEmail(user.email)
            ?: throw UserException("User ${user.id} has no Keycloak ID and cannot be updated in Keycloak", "BAD_REQUEST")

        // update Keycloak using the Keycloak id (String)
        val firstName = dto.fullName?.split(" ")?.firstOrNull()
        val lastName = dto.fullName
            ?.split(" ")
            ?.drop(1)
            ?.joinToString(" ")
            ?.ifEmpty { null }

        kc.updateUser(kcId, dto.email ?: user.email, firstName, lastName, mapOf("organization" to (dto.organization ?: user.organization)))
        if (!dto.password.isNullOrBlank()) {
            kc.setPassword(kcId, dto.password)
        }

        // Update only the fields that are not null in the DTO
        user.also {
            it.fullName = dto.fullName ?: it.fullName
            it.email = dto.email ?: it.email
            it.organization = dto.organization ?: it.organization
            it.role = dto.role ?: it.role
            it.department = dto.department ?: it.department
            it.storageQuota = dto.storageQuota ?: it.storageQuota
            it.notes = dto.notes ?: it.notes
            it.updatedAt = Instant.now()
        }

        // Save the updated entity and return its DTO
        val updatedUser = userRepository.save(user)
        return updatedUser.toDTO()
    }

    override fun deleteUser(id: UUID) {
        // First, check if the user exists
        val user = userRepository.findById(id)
            .orElseThrow { UserNotFoundException(id) }

        // delete from Keycloak: resolve Keycloak id by email (string)
        val kcId = kc.findUserIdByEmail(user.email)
        if (kcId != null) {
            kc.deleteUser(kcId)
        }

        // If it exists, delete it
        userRepository.deleteById(id)
    }

    override fun getDepartment(id: UUID): String? {
        val user = userRepository.findById(id)
            .orElseThrow { UserNotFoundException(id) }
        return user.department
    }

    @Transactional(readOnly = true)
    override fun getUserIdsByDepartment(department: String): List<String> {
        return userRepository.findByDepartment(department, Pageable.unpaged())
            .content
            .map { it.id.toString() }
    }

    @Transactional(readOnly = true)
    override fun getAllUserRoles(): List<String>{
        return Role.values().map { it.name }
    }
}