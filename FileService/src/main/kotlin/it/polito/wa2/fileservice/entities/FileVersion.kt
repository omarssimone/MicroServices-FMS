package it.polito.wa2.fileservice.entities

import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import java.time.Instant
import java.util.UUID

@Entity
data class FileVersion(
    @Id
    val id: String = UUID.randomUUID().toString(),

    @ManyToOne(optional = false)
    @JoinColumn(name = "file_id")
    var file: File? = null,

    var versionNumber: Int = 1,

    var filename: String? = null,
    var contentType: String? = null,
    var size: Long = 0L,
    var checksum: String? = null,
    var uploadedAt: Instant = Instant.now(),

    var bucket: String? = null,
    var objectKey: String? = null,

    @Column(columnDefinition = "TEXT")
    var summary: String? = null,

    @ElementCollection(fetch = FetchType.EAGER)
    var tags: MutableList<String> = mutableListOf(),

    var sensitivity: String? = null
)
