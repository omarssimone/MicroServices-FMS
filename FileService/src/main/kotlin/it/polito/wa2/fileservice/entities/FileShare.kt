package it.polito.wa2.fileservice.entities

import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "file_shares")
data class FileShare(
    @Id
    val id: String = UUID.randomUUID().toString(),

    @ManyToOne(optional = false)
    @JoinColumn(name = "file_id")
    var file: File? = null,

    @Column(nullable = false)
    var sharedWithUserId: String="",

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var permission: SharePermission = SharePermission.READ,

    val createdAt: Instant = Instant.now(),
    var updatedAt: Instant = Instant.now()
)

enum class SharePermission {
    READ, WRITE
}
