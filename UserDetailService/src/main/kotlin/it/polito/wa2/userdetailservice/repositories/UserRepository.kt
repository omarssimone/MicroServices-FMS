package it.polito.wa2.userdetailservice.repositories

import it.polito.wa2.userdetailservice.entities.User
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

/**
 * Spring Data JPA repository for the User entity.
 * This interface automatically provides CRUD operations
 * (Create, Read, Update, Delete) for the User entity.
 */
@Repository
interface UserRepository : JpaRepository<User, UUID> {

    fun existsByEmail(email: String): Boolean

    fun findByEmail(email: String): User?

    fun findByDepartment(department: String, pageable: Pageable): Page<User>
}
