package it.polito.wa2.fileservice.entities

import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Lob
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.OrderBy
import jakarta.persistence.JoinColumn
import java.time.Instant
import java.util.UUID

@Entity
data class File(
    @Id
    val id: String = UUID.randomUUID().toString(),

    var ownerId: String? = null,

    var latestFilename: String? = null,
    var latestContentType: String? = null,
    var latestChecksum: String? = null,
    var latestSize: Long? = null,

    val createdAt: Instant = Instant.now(),
    var updatedAt: Instant = Instant.now(),

    @Lob
    @Column(columnDefinition = "TEXT")
    var sharingRulesJson: String? = null,

    @OneToMany(mappedBy = "file", cascade = [CascadeType.ALL], orphanRemoval = true)
    @OrderBy("versionNumber ASC")
    var versions: MutableList<FileVersion> = mutableListOf(),


    @OneToMany(mappedBy = "file", cascade = [CascadeType.ALL], orphanRemoval = true)
    var shares: MutableList<FileShare> = mutableListOf(),

    @ManyToOne
    @JoinColumn(name = "current_version_id")
    var currentVersion: FileVersion? = null
)
