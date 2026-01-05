package it.polito.wa2.userdetailservice

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import it.polito.wa2.userdetailservice.dtos.CreateUserDTO
import it.polito.wa2.userdetailservice.exceptions.EmailAlreadyExistsException
import it.polito.wa2.userdetailservice.repositories.UserRepository
import it.polito.wa2.userdetailservice.services.UserServiceImpl
import it.polito.wa2.userdetailservice.entities.Role
import java.util.UUID

class UserUnitTests {
    @Test
    fun `createUser throws EmailAlreadyExistsException if email exists`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val dto = CreateUserDTO(
            fullName = "Test User",
            email = "test@example.com",
            organization = "TestOrg",
            role = Role.ADMIN,
            department = null,
            storageQuota = null,
            notes = null
        )
        Mockito.`when`(userRepository.existsByEmail(dto.email)).thenReturn(true)
        assertThrows(EmailAlreadyExistsException::class.java) {
            service.createUser(dto)
        }
    }

    @Test
    fun `createUser saves and returns UserDTO if email does not exist`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val dto = CreateUserDTO(
            fullName = "New User",
            email = "new@example.com",
            organization = "NewOrg",
            role = Role.EDITOR,
            department = "IT",
            storageQuota = 1000L,
            notes = "Test note"
        )
        Mockito.`when`(userRepository.existsByEmail(dto.email)).thenReturn(false)
        val entity = dto.toEntity()
        val savedEntity = it.polito.wa2.userdetailservice.entities.User(
            id = UUID.randomUUID(),
            fullName = entity.fullName,
            email = entity.email,
            organization = entity.organization,
            role = entity.role,
            department = entity.department,
            storageQuota = entity.storageQuota,
            notes = entity.notes
        )
        Mockito.`when`(userRepository.save(Mockito.any())).thenReturn(savedEntity)
        val result = service.createUser(dto)
        assertEquals(dto.email, result.email)
        assertEquals(dto.fullName, result.fullName)
        assertEquals(dto.organization, result.organization)
        assertEquals(dto.role, result.role)
        assertEquals(dto.department, result.department)
        assertEquals(dto.storageQuota, result.storageQuota)
        assertEquals(dto.notes, result.notes)
    }

    @Test
    fun `getById returns UserDTO if user exists`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        val entity = it.polito.wa2.userdetailservice.entities.User(
            id = id,
            fullName = "Mario Rossi",
            email = "mario.rossi@example.com",
            organization = "PoliTO",
            role = Role.VIEWER,
            department = "Dipartimento IT",
            storageQuota = 500L,
            notes = "Note test"
        )
        Mockito.`when`(userRepository.findById(id)).thenReturn(java.util.Optional.of(entity))
        val result = service.getById(id)
        assertEquals(entity.email, result.email)
        assertEquals(entity.fullName, result.fullName)
        assertEquals(entity.organization, result.organization)
        assertEquals(entity.role, result.role)
        assertEquals(entity.department, result.department)
        assertEquals(entity.storageQuota, result.storageQuota)
        assertEquals(entity.notes, result.notes)
    }

    @Test
    fun `getById throws UserNotFoundException if user does not exist`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        Mockito.`when`(userRepository.findById(id)).thenReturn(java.util.Optional.empty())
        assertThrows(it.polito.wa2.userdetailservice.exceptions.UserNotFoundException::class.java) {
            service.getById(id)
        }
    }

    @Test
    fun `deleteUser calls repository deleteById`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        Mockito.`when`(userRepository.existsById(id)).thenReturn(true)
        service.deleteUser(id)
        Mockito.verify(userRepository).deleteById(id)
    }

    @Test
    fun `getAll returns paginated list of users`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val pageable = org.springframework.data.domain.PageRequest.of(0, 2)
        val user1 = it.polito.wa2.userdetailservice.entities.User(
            id = UUID.randomUUID(),
            fullName = "Alice Bianchi",
            email = "alice@example.com",
            organization = "Org1",
            role = Role.ADMIN,
            department = "Dept1",
            storageQuota = 100L,
            notes = "Note1"
        )
        val user2 = it.polito.wa2.userdetailservice.entities.User(
            id = UUID.randomUUID(),
            fullName = "Bob Verdi",
            email = "bob@example.com",
            organization = "Org2",
            role = Role.EDITOR,
            department = "Dept2",
            storageQuota = 200L,
            notes = "Note2"
        )
        val page = org.springframework.data.domain.PageImpl(listOf(user1, user2), pageable, 2)
        Mockito.`when`(userRepository.findAll(pageable)).thenReturn(page)
        val result = service.getAll(pageable)
        assertEquals(2, result.content.size)
        assertEquals("Alice Bianchi", result.content[0].fullName)
        assertEquals("Bob Verdi", result.content[1].fullName)
    }

    @Test
    fun `getAll returns empty page if no users exist`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val pageable = org.springframework.data.domain.PageRequest.of(0, 10)
        val page = org.springframework.data.domain.PageImpl<it.polito.wa2.userdetailservice.entities.User>(listOf(), pageable, 0)
        Mockito.`when`(userRepository.findAll(pageable)).thenReturn(page)
        val result = service.getAll(pageable)
        assertEquals(0, result.content.size)
    }

    @Test
    fun `getAll returns single user if only one exists`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val pageable = org.springframework.data.domain.PageRequest.of(0, 10)
        val user = it.polito.wa2.userdetailservice.entities.User(
            id = UUID.randomUUID(),
            fullName = "Solo User",
            email = "solo@example.com",
            organization = "SoloOrg",
            role = Role.ADMIN,
            department = null,
            storageQuota = null,
            notes = null
        )
        val page = org.springframework.data.domain.PageImpl(listOf(user), pageable, 1)
        Mockito.`when`(userRepository.findAll(pageable)).thenReturn(page)
        val result = service.getAll(pageable)
        assertEquals(1, result.content.size)
        assertEquals("Solo User", result.content[0].fullName)
    }

    @Test
    fun `updateUser updates and returns UserDTO`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        val existingEntity = it.polito.wa2.userdetailservice.entities.User(
            id = id,
            fullName = "Old Name",
            email = "old@example.com",
            organization = "OldOrg",
            role = Role.VIEWER,
            department = "OldDept",
            storageQuota = 100L,
            notes = "Old notes"
        )
        Mockito.`when`(userRepository.findById(id)).thenReturn(java.util.Optional.of(existingEntity))
        val updateDto = it.polito.wa2.userdetailservice.dtos.UpdateUserDTO(
            fullName = "New Name",
            email = "new@example.com",
            organization = "NewOrg",
            role = Role.ADMIN,
            department = "NewDept",
            storageQuota = 200L,
            notes = "New notes"
        )
        existingEntity.fullName = updateDto.fullName ?: existingEntity.fullName
        existingEntity.email = updateDto.email ?: existingEntity.email
        existingEntity.organization = updateDto.organization ?: existingEntity.organization
        existingEntity.role = updateDto.role ?: existingEntity.role
        existingEntity.department = updateDto.department ?: existingEntity.department
        existingEntity.storageQuota = updateDto.storageQuota ?: existingEntity.storageQuota
        existingEntity.notes = updateDto.notes ?: existingEntity.notes
        Mockito.`when`(userRepository.save(existingEntity)).thenReturn(existingEntity)
        val result = service.updateUser(id, updateDto)
        assertEquals(updateDto.fullName, result.fullName)
        assertEquals(updateDto.email, result.email)
        assertEquals(updateDto.organization, result.organization)
        assertEquals(updateDto.role, result.role)
        assertEquals(updateDto.department, result.department)
        assertEquals(updateDto.storageQuota, result.storageQuota)
        assertEquals(updateDto.notes, result.notes)
    }

    @Test
    fun `updateUser throws EmailAlreadyExistsException if new email already exists`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        val existingEntity = it.polito.wa2.userdetailservice.entities.User(
            id = id,
            fullName = "Old Name",
            email = "old@example.com",
            organization = "OldOrg",
            role = Role.VIEWER,
            department = "OldDept",
            storageQuota = 100L,
            notes = "Old notes"
        )
        Mockito.`when`(userRepository.findById(id)).thenReturn(java.util.Optional.of(existingEntity))
        val updateDto = it.polito.wa2.userdetailservice.dtos.UpdateUserDTO(
            fullName = "New Name",
            email = "existing@example.com",
            organization = "NewOrg",
            role = Role.ADMIN,
            department = "NewDept",
            storageQuota = 200L,
            notes = "New notes"
        )
        Mockito.`when`(userRepository.existsByEmail("existing@example.com")).thenReturn(true)
        assertThrows(EmailAlreadyExistsException::class.java) {
            service.updateUser(id, updateDto)
        }
    }

    @Test
    fun `deleteUser throws UserNotFoundException if user does not exist`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        Mockito.`when`(userRepository.existsById(id)).thenReturn(false)
        assertThrows(it.polito.wa2.userdetailservice.exceptions.UserNotFoundException::class.java) {
            service.deleteUser(id)
        }
    }

    @Test
    fun `createUser works with optional fields null`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val dto = CreateUserDTO(
            fullName = "Null User",
            email = "null@example.com",
            organization = "NullOrg",
            role = Role.VIEWER,
            department = null,
            storageQuota = null,
            notes = null
        )
        Mockito.`when`(userRepository.existsByEmail(dto.email)).thenReturn(false)
        val entity = dto.toEntity()
        val savedEntity = it.polito.wa2.userdetailservice.entities.User(
            id = UUID.randomUUID(),
            fullName = entity.fullName,
            email = entity.email,
            organization = entity.organization,
            role = entity.role,
            department = entity.department,
            storageQuota = entity.storageQuota,
            notes = entity.notes
        )
        Mockito.`when`(userRepository.save(Mockito.any())).thenReturn(savedEntity)
        val result = service.createUser(dto)
        assertEquals(dto.email, result.email)
        assertNull(result.department)
        assertNull(result.storageQuota)
        assertNull(result.notes)
    }

    @Test
    fun `updateUser with all fields null does not change user`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        val existingEntity = it.polito.wa2.userdetailservice.entities.User(
            id = id,
            fullName = "Keep Name",
            email = "keep@example.com",
            organization = "KeepOrg",
            role = Role.EDITOR,
            department = "KeepDept",
            storageQuota = 123L,
            notes = "Keep notes"
        )
        Mockito.`when`(userRepository.findById(id)).thenReturn(java.util.Optional.of(existingEntity))
        val updateDto = it.polito.wa2.userdetailservice.dtos.UpdateUserDTO(
            fullName = null,
            email = null,
            organization = null,
            role = null,
            department = null,
            storageQuota = null,
            notes = null
        )
        Mockito.`when`(userRepository.save(existingEntity)).thenReturn(existingEntity)
        val result = service.updateUser(id, updateDto)
        assertEquals("Keep Name", result.fullName)
        assertEquals("keep@example.com", result.email)
        assertEquals("KeepOrg", result.organization)
        assertEquals(Role.EDITOR, result.role)
        assertEquals("KeepDept", result.department)
        assertEquals(123L, result.storageQuota)
        assertEquals("Keep notes", result.notes)
    }

    @Test
    fun `updateUser with only some fields changes only those fields`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        val existingEntity = it.polito.wa2.userdetailservice.entities.User(
            id = id,
            fullName = "Partial Name",
            email = "partial@example.com",
            organization = "PartialOrg",
            role = Role.VIEWER,
            department = "PartialDept",
            storageQuota = 321L,
            notes = "Partial notes"
        )
        Mockito.`when`(userRepository.findById(id)).thenReturn(java.util.Optional.of(existingEntity))
        val updateDto = it.polito.wa2.userdetailservice.dtos.UpdateUserDTO(
            fullName = "Changed Name",
            email = null,
            organization = null,
            role = Role.ADMIN,
            department = null,
            storageQuota = null,
            notes = "Changed notes"
        )
        existingEntity.fullName = updateDto.fullName ?: existingEntity.fullName
        existingEntity.role = updateDto.role ?: existingEntity.role
        existingEntity.notes = updateDto.notes ?: existingEntity.notes
        Mockito.`when`(userRepository.save(existingEntity)).thenReturn(existingEntity)
        val result = service.updateUser(id, updateDto)
        assertEquals("Changed Name", result.fullName)
        assertEquals(Role.ADMIN, result.role)
        assertEquals("Changed notes", result.notes)
        assertEquals("partial@example.com", result.email)
        assertEquals("PartialOrg", result.organization)
        assertEquals("PartialDept", result.department)
        assertEquals(321L, result.storageQuota)
    }

    @Test
    fun `updateUser with same email does not check for existence and updates other fields`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        val existingEntity = it.polito.wa2.userdetailservice.entities.User(
            id = id,
            fullName = "Same Name",
            email = "same@example.com",
            organization = "SameOrg",
            role = Role.VIEWER,
            department = "SameDept",
            storageQuota = 111L,
            notes = "Same notes"
        )
        Mockito.`when`(userRepository.findById(id)).thenReturn(java.util.Optional.of(existingEntity))
        val updateDto = it.polito.wa2.userdetailservice.dtos.UpdateUserDTO(
            fullName = "Updated Name",
            email = "same@example.com", // stessa email
            organization = "UpdatedOrg",
            role = Role.ADMIN,
            department = "UpdatedDept",
            storageQuota = 222L,
            notes = "Updated notes"
        )
        Mockito.`when`(userRepository.save(existingEntity)).thenReturn(existingEntity)
        val result = service.updateUser(id, updateDto)
        assertEquals("Updated Name", result.fullName)
        assertEquals("same@example.com", result.email)
        assertEquals("UpdatedOrg", result.organization)
        assertEquals(Role.ADMIN, result.role)
        assertEquals("UpdatedDept", result.department)
        assertEquals(222L, result.storageQuota)
        assertEquals("Updated notes", result.notes)
        Mockito.verify(userRepository, Mockito.never()).existsByEmail("same@example.com")
    }

    @Test
    fun `updateUser with email null and other fields updated`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val id = UUID.randomUUID()
        val existingEntity = it.polito.wa2.userdetailservice.entities.User(
            id = id,
            fullName = "Original Name",
            email = "original@example.com",
            organization = "OriginalOrg",
            role = Role.EDITOR,
            department = "OriginalDept",
            storageQuota = 555L,
            notes = "Original notes"
        )
        Mockito.`when`(userRepository.findById(id)).thenReturn(java.util.Optional.of(existingEntity))
        val updateDto = it.polito.wa2.userdetailservice.dtos.UpdateUserDTO(
            fullName = "Updated Name",
            email = null, // email null
            organization = "UpdatedOrg",
            role = null,
            department = null,
            storageQuota = null,
            notes = null
        )
        existingEntity.fullName = updateDto.fullName ?: existingEntity.fullName
        existingEntity.organization = updateDto.organization ?: existingEntity.organization
        Mockito.`when`(userRepository.save(existingEntity)).thenReturn(existingEntity)
        val result = service.updateUser(id, updateDto)
        assertEquals("Updated Name", result.fullName)
        assertEquals("original@example.com", result.email)
        assertEquals("UpdatedOrg", result.organization)
        assertEquals(Role.EDITOR, result.role)
        assertEquals("OriginalDept", result.department)
        assertEquals(555L, result.storageQuota)
        assertEquals("Original notes", result.notes)
        Mockito.verify(userRepository, Mockito.never()).existsByEmail(Mockito.anyString())
    }

    @Test
    fun `updateUser loop coverage with N users`() {
        val userRepository = Mockito.mock(UserRepository::class.java)
        val service = UserServiceImpl(userRepository)
        val N = 5
        val ids = List(N) { UUID.randomUUID() }
        val entities = ids.mapIndexed { i, id ->
            it.polito.wa2.userdetailservice.entities.User(
                id = id,
                fullName = "User $i",
                email = "user$i@example.com",
                organization = "Org$i",
                role = Role.VIEWER,
                department = "Dept$i",
                storageQuota = (100L + i),
                notes = "Notes $i"
            )
        }
        entities.forEachIndexed { i, entity ->
            Mockito.`when`(userRepository.findById(entity.id!!)).thenReturn(java.util.Optional.of(entity))
            val updateDto = it.polito.wa2.userdetailservice.dtos.UpdateUserDTO(
                fullName = "Updated $i",
                email = "user$i@example.com",
                organization = "UpdatedOrg$i",
                role = Role.ADMIN,
                department = "UpdatedDept$i",
                storageQuota = (200L + i),
                notes = "Updated notes $i"
            )
            Mockito.`when`(userRepository.save(entity)).thenReturn(entity)
            val result = service.updateUser(entity.id!!, updateDto)
            assertEquals("Updated $i", result.fullName)
            assertEquals("user$i@example.com", result.email)
            assertEquals("UpdatedOrg$i", result.organization)
            assertEquals(Role.ADMIN, result.role)
            assertEquals("UpdatedDept$i", result.department)
            assertEquals(200L + i, result.storageQuota)
            assertEquals("Updated notes $i", result.notes)
        }
    }
}