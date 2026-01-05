package it.polito.wa2.fileservice.repository

import it.polito.wa2.fileservice.entities.FileShare
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface FileShareRepository : JpaRepository<FileShare, String> {
    fun findByFile_Id(fileId: String): List<FileShare>
    fun findBySharedWithUserId(userId: String): List<FileShare>
    fun existsByFile_IdAndSharedWithUserId(fileId: String, userId: String): Boolean
}
