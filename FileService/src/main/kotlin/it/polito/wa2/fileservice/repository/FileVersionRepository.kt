package it.polito.wa2.fileservice.repository

import it.polito.wa2.fileservice.entities.FileVersion
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface FileVersionRepository : JpaRepository<FileVersion, String> {
    fun countByFile_Id(fileId: String): Long
    fun findTopByFile_IdOrderByVersionNumberDesc(fileId: String): FileVersion?
}
