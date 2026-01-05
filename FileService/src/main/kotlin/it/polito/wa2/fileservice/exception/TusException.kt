package it.polito.wa2.fileservice.exception

open class DomainException(message: String, val errorCode: String, cause: Throwable? = null) : RuntimeException(message, cause)

class UploadNotFoundException(val uploadId: String) : DomainException("Upload with id $uploadId not found", "UPLOAD_NOT_FOUND")
class InvalidOffsetException(val expected: Long?, val received: Long?) : DomainException("Invalid upload offset: expected=$expected, received=$received", "INVALID_OFFSET")
class InvalidTusVersionException(val receivedVersion: String?, val supportedVersion: String) : DomainException("Invalid Tus-Resumable header: received=$receivedVersion, supported=$supportedVersion", "INVALID_TUS_VERSION")
class UnsupportedTusMediaTypeException(val receivedType: String?) : DomainException("Unsupported Content-Type for TUS patch: $receivedType", "UNSUPPORTED_MEDIA_TYPE")
class UploadGoneException(val uploadId: String? = null): DomainException("Upload ${uploadId?.let { "($it) " } ?: ""}has been removed or is no longer available", "UPLOAD_GONE")
class UploadLengthExceededException(val provided: Long, val maxAllowed: Long): DomainException("Upload length $provided exceeded the maximum allowed size $maxAllowed", "UPLOAD_LENGTH_EXCEEDED")
class UploadBadRequestException(val reason: String = ""): DomainException("Bad request for upload operation${if (reason.isNotEmpty()) ": $reason" else ""}", "UPLOAD_BAD_REQUEST")
class UploadConflictException(val reason: String): DomainException("Conflict in upload operation: $reason", "UPLOAD_CONFLICT")
class UploadStorageException(val reason: String, val storageCause: Throwable? = null): DomainException("A storage error occurred during upload operation: $reason", "STORAGE_UNAVAILABLE", storageCause)
class UploadAlreadyCompletedException(val uploadId: String) : DomainException("Upload $uploadId already completed", "UPLOAD_ALREADY_COMPLETED")
class UploadOffsetMismatchException(val uploadId: String, val expected: Long, val received: Long) : DomainException("Offset mismatch for upload $uploadId: expected=$expected, received=$received", "OFFSET_MISMATCH")
class ChecksumMismatchException(val uploadId: String, val expected: String, val actual: String) : DomainException("Checksum verification failed for upload $uploadId. Expected: $expected, Actual: $actual", "CHECKSUM_MISMATCH")
class FileNotFoundException(val fileId: String) : DomainException("File with id $fileId not found", "FILE_NOT_FOUND")
class FileShareException(val reason: String) : DomainException("File share error: $reason", "FILE_SHARE_ERROR")
class AccessDeniedException(val reason: String) : DomainException("Access denied: $reason", "ACCESS_DENIED")
