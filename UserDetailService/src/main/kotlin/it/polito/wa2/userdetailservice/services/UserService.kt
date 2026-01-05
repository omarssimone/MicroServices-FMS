package it.polito.wa2.userdetailservice.services

import it.polito.wa2.userdetailservice.dtos.CreateUserDTO
import it.polito.wa2.userdetailservice.dtos.UpdateUserDTO
import it.polito.wa2.userdetailservice.dtos.UserDTO
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import java.util.UUID

/**
 * Service layer interface for User operations.
 * Defines the business logic for managing users.
 */
interface UserService {

    /**
     * Retrieves a paginated list of all users.
     * @return a page of UserDTOs.
     */
    fun getAll(pageable: Pageable): Page<UserDTO>

    /**
     * Retrieves a paginated list of users filtered by department.
     * @param department The department to filter users by.
     * @return a page of UserDTOs belonging to the specified department.
     */
    fun getAllByDepartment(department: String, pageable: Pageable): Page<UserDTO>

    /**
     * Retrieves a specific user by their ID.
     * @param id The UUID of the user to find.
     * @return The UserDTO if found, otherwise throws an exception.
     */
    fun getById(id: UUID): UserDTO

    /**
     * Creates a new user based on the provided data.
     * @param dto The DTO containing new user details.
     ** @return The DTO of the newly created user.
     */
    fun createUser(dto: CreateUserDTO): UserDTO

    /**
     * Updates an existing user's details.
     * @param id The UUID of the user to update.
     * @param dto The DTO containing the fields to update.
     * @return The DTO of the updated user.
     */
    fun updateUser(id: UUID, dto: UpdateUserDTO): UserDTO

    /**
     * Deletes a user by their ID.
     * @param id The UUID of the user to delete.
     */
    fun deleteUser(id: UUID)

    fun getDepartment(id: UUID): String?

    /**
     * Retrieves a list of user IDs in a specific department.
     * @param department The department to filter users by.
     * @return A list of user IDs (as strings) belonging to the specified department.
     */
    fun getUserIdsByDepartment(department: String): List<String>

    fun getAllUserRoles(): List<String>
}