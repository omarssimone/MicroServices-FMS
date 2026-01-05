package it.polito.wa2.fileservice.repository

import it.polito.wa2.fileservice.entities.Upload
import it.polito.wa2.fileservice.entities.UploadStatus
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
interface UploadRepository: JpaRepository<Upload, String>{
    fun findByStatus(status: UploadStatus, pageable: Pageable): Page<Upload>
    fun findByFileId(fileId: String): List<Upload>


    @Query("SELECT u FROM Upload u WHERE u.expiresAt < :now AND u.status NOT IN ('DELETED', 'EXPIRED', 'COMPLETED')")
    fun findExpiredUploads(@Param("now") now: Instant): List<Upload>
}

