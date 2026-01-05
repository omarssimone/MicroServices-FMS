package it.polito.wa2.userdetailservice.entities

import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.Instant
import java.util.UUID

/**
 * Supported application roles.
 * Persisted as a string in the database thanks to EnumType.STRING.
 */
enum class Role {
    ADMIN,
    EDITOR,
    VIEWER
}

/**
 * JPA entity representing a system user.
 * Contains identifying information, organizational data and auditing metadata.
 * Annotations drive persistence to a relational database.
 */
@Entity
@Table(name = "users")
class User(
    // Primary key: UUID
    @Id
    var id: UUID? = null,

    // Full name of the user (required)
    @Column(nullable = false)
    var fullName: String,

    // Unique email used for identification/login (required)
    @Column(nullable = false, unique = true)
    var email: String,

    // Organization the user belongs to (required)
    @Column(nullable = false)
    var organization: String,

    // User role; persisted as a string in the DB
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var role: Role,

    // Department or unit, optional
    var department: String? = null,

    // Storage quota assigned in bytes, optional
    var storageQuota: Long? = null,

    // Free long-form notes; mapped to TEXT to avoid length limits
    @Column(columnDefinition = "TEXT")
    var notes: String? = null,

    // Creation timestamp automatically populated by Hibernate
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    var createdAt: Instant? = null,

    // Last update timestamp automatically populated by Hibernate
    @UpdateTimestamp
    @Column(nullable = false)
    var updatedAt: Instant? = null
)