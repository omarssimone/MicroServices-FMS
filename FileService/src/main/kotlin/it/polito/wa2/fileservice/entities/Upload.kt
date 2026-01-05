package it.polito.wa2.fileservice.entities

import jakarta.persistence.CollectionTable
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.OrderColumn
import jakarta.persistence.Table
import jakarta.persistence.Version
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "uploads")
data class Upload(
    @Id
    val id: String = UUID.randomUUID().toString(),

    var fileId: String? = null,

    val createdAt: Instant = Instant.now(),
    var completedAt: Instant? = null,
    var expiresAt: Instant = Instant.now().plusSeconds(24 * 3600),

    var uploadLength: Long? = null,

    var currentOffset: Long = 0L,

    var filename: String? = null,
    var contentType: String? = null,
    var checksum: String? = null,

    var bucket: String? = null,
    var objectKey: String? = null,
    var finalChecksum: String? = null,

    @ElementCollection
    @CollectionTable(name = "upload_part_sizes", joinColumns = [JoinColumn(name = "upload_id")])
    @OrderColumn(name = "part_index")
    var partSizes: MutableList<Long> = mutableListOf(),

    var nextPartIndex: Int = 0,

    @Enumerated(EnumType.STRING)
    var status: UploadStatus = UploadStatus.PENDING,

    @Enumerated(EnumType.STRING)
    var mergeMode: MergeMode? = null,

    @Version
    var version: Long? = null
)

enum class UploadStatus {
    PENDING, UPLOADING, COMPLETED, FAILED, DELETED, EXPIRED
}

enum class MergeMode {
    SERVER_SIDE, CLIENT_SIDE
}
