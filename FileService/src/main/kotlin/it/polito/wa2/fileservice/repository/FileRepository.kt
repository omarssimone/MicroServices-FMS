package it.polito.wa2.fileservice.repository

import it.polito.wa2.fileservice.entities.File
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface FileRepository : JpaRepository<File, String> {
    fun findByLatestContentType(contentType: String, pageable: Pageable): Page<File>

    fun findAllByOwnerIdIn(ownerIds: List<String>, pageable: Pageable): Page<File>

    @Query("SELECT f.ownerId FROM File f WHERE f.id = :id")
    fun findOwnerIdByFileId(id: String): java.util.Optional<String>

    @Query("SELECT DISTINCT f FROM File f LEFT JOIN f.shares s WHERE f.ownerId = :userId OR s.sharedWithUserId = :userId")
    fun findAllVisibleForStaff(@Param("userId") userId: String, pageable: Pageable): Page<File>

    @Query("SELECT DISTINCT f FROM File f INNER JOIN f.shares s WHERE s.sharedWithUserId = :userId AND f.ownerId <> :userId")
    fun findAllSharedWithUser(@Param("userId") userId: String, pageable: Pageable): Page<File>

    @Query("SELECT DISTINCT f FROM File f LEFT JOIN f.shares s WHERE f.ownerId IN :departmentUserIds OR f.ownerId = :currentUserId OR s.sharedWithUserId = :currentUserId")
    fun findAllVisibleForManager(
        @Param("departmentUserIds") departmentUserIds: List<String>,
        @Param("currentUserId") currentUserId: String,
        pageable: Pageable
    ): Page<File>
}
