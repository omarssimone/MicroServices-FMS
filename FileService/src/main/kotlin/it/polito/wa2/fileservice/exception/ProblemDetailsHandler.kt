package it.polito.wa2.fileservice.exception

import it.polito.wa2.fileservice.controllers.BasicController
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import java.net.URI

@RestControllerAdvice
class ProblemDetailsHandler: ResponseEntityExceptionHandler() {

    private val logger = LoggerFactory.getLogger(javaClass)

    private fun createProblemDetail(
        status: HttpStatus,
        detail: String,
        errorCode: String,
        uploadId: String? = null
    ): ProblemDetail {
        val problemDetail = ProblemDetail.forStatusAndDetail(status, detail)
        problemDetail.type = URI("https://api.example.com/errors/$errorCode")
        problemDetail.title = errorCode
        if (uploadId != null) {
            problemDetail.setProperty("uploadId", uploadId)
        }
        problemDetail.setProperty("timestamp", System.currentTimeMillis())
        return problemDetail
    }

    @ExceptionHandler(UploadNotFoundException::class)
    fun handleUploadNotFound(e: UploadNotFoundException): ResponseEntity<ProblemDetail> {
        logger.warn("event=upload_not_found uploadId={} message={}", e.uploadId, e.message)
        val problemDetail = createProblemDetail(
            HttpStatus.NOT_FOUND,
            e.message!!,
            e.errorCode,
            e.uploadId
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problemDetail)
    }

    @ExceptionHandler(InvalidOffsetException::class)
    fun handleInvalidOffset(e: InvalidOffsetException): ResponseEntity<ProblemDetail> {
        logger.warn("event=invalid_offset expected={} received={} message={}", e.expected, e.received, e.message)
        val problemDetail = createProblemDetail(
            HttpStatus.CONFLICT,
            e.message!!,
            e.errorCode
        )
        problemDetail.setProperty("expected", e.expected)
        problemDetail.setProperty("received", e.received)
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problemDetail)
    }

    @ExceptionHandler(InvalidTusVersionException::class)
    fun handleInvalidTusVersion(e: InvalidTusVersionException): ResponseEntity<ProblemDetail> {
        logger.warn("event=invalid_tus_version received={} supported={}", e.receivedVersion, e.supportedVersion)
        val problemDetail = createProblemDetail(
            HttpStatus.PRECONDITION_FAILED,
            e.message!!,
            e.errorCode
        )
        val headers = HttpHeaders()
        headers.add("Tus-Version", BasicController.TUS_VERSION)
        headers.add("Tus-Resumable", BasicController.TUS_VERSION)
        return ResponseEntity(problemDetail, headers, HttpStatus.PRECONDITION_FAILED)
    }

    @ExceptionHandler(UnsupportedTusMediaTypeException::class)
    fun handleUnsupportedMediaType(e: UnsupportedTusMediaTypeException): ResponseEntity<ProblemDetail> {
        logger.warn("event=unsupported_media_type receivedType={}", e.receivedType)
        val problemDetail = createProblemDetail(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            e.message!!,
            e.errorCode
        )
        problemDetail.setProperty("receivedContentType", e.receivedType)
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(problemDetail)
    }

    @ExceptionHandler(UploadGoneException::class)
    fun handleUploadGone(e: UploadGoneException): ResponseEntity<ProblemDetail> {
        logger.warn("event=upload_gone uploadId={} message={}", e.uploadId, e.message)
        val problemDetail = createProblemDetail(
            HttpStatus.GONE,
            e.message!!,
            e.errorCode,
            e.uploadId
        )
        return ResponseEntity.status(HttpStatus.GONE).body(problemDetail)
    }

    @ExceptionHandler(UploadLengthExceededException::class)
    fun handleUploadLengthExceeded(e: UploadLengthExceededException): ResponseEntity<ProblemDetail> {
        logger.warn("event=upload_length_exceeded provided={} maxAllowed={}", e.provided, e.maxAllowed)
        val problemDetail = createProblemDetail(
            HttpStatus.PAYLOAD_TOO_LARGE,
            e.message!!,
            e.errorCode
        )
        problemDetail.setProperty("provided", e.provided)
        problemDetail.setProperty("maxAllowed", e.maxAllowed)
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(problemDetail)
    }

    @ExceptionHandler(UploadBadRequestException::class)
    fun handleUploadBadRequest(e: UploadBadRequestException): ResponseEntity<ProblemDetail> {
        logger.warn("event=upload_bad_request reason={}", e.reason)
        val problemDetail = createProblemDetail(
            HttpStatus.BAD_REQUEST,
            e.message!!,
            e.errorCode
        )
        if (e.reason.isNotEmpty()) {
            problemDetail.setProperty("reason", e.reason)
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problemDetail)
    }

    @ExceptionHandler(UploadConflictException::class)
    fun handleUploadConflict(e: UploadConflictException): ResponseEntity<ProblemDetail> {
        logger.warn("event=upload_conflict reason={}", e.reason)
        val problemDetail = createProblemDetail(
            HttpStatus.CONFLICT,
            e.message!!,
            e.errorCode
        )
        problemDetail.setProperty("reason", e.reason)
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problemDetail)
    }

    @ExceptionHandler(UploadStorageException::class)
    fun handleUploadStorage(e: UploadStorageException): ResponseEntity<ProblemDetail> {
        logger.error("event=storage_unavailable reason={} cause={}", e.reason, e.storageCause?.message)
        val problemDetail = createProblemDetail(
            HttpStatus.SERVICE_UNAVAILABLE,
            e.message!!,
            e.errorCode
        )
        problemDetail.setProperty("reason", e.reason)
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problemDetail)
    }

    @ExceptionHandler(UploadOffsetMismatchException::class)
    fun handleUploadOffsetMismatch(e: UploadOffsetMismatchException): ResponseEntity<ProblemDetail> {
        logger.warn("event=offset_mismatch uploadId={} expected={} received={}", e.uploadId, e.expected, e.received)
        val problemDetail = createProblemDetail(
            HttpStatus.CONFLICT,
            e.message!!,
            e.errorCode,
            e.uploadId
        )
        problemDetail.setProperty("expected", e.expected)
        problemDetail.setProperty("received", e.received)
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problemDetail)
    }

    @ExceptionHandler(UploadAlreadyCompletedException::class)
    fun handleUploadAlreadyCompleted(e: UploadAlreadyCompletedException): ResponseEntity<ProblemDetail> {
        logger.warn("event=upload_already_completed uploadId={}", e.uploadId)
        val problemDetail = createProblemDetail(
            HttpStatus.CONFLICT,
            e.message!!,
            e.errorCode,
            e.uploadId
        )
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problemDetail)
    }

    @ExceptionHandler(ChecksumMismatchException::class)
    fun handleChecksumMismatch(e: ChecksumMismatchException): ResponseEntity<ProblemDetail> {
        logger.error("event=checksum_mismatch uploadId={} expected={} actual={}", e.uploadId, e.expected, e.actual)
        val problemDetail = createProblemDetail(
            HttpStatus.BAD_REQUEST,
            e.message!!,
            e.errorCode,
            e.uploadId
        )
        problemDetail.setProperty("expected", e.expected)
        problemDetail.setProperty("actual", e.actual)
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problemDetail)
    }

    @ExceptionHandler(Exception::class)
    fun handleGenericException(e: Exception): ResponseEntity<ProblemDetail> {
        logger.error("event=unexpected_error message={} stackTrace={}", e.message, e.stackTraceToString().take(500))
        val problemDetail = ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "An unexpected error occurred"
        )
        problemDetail.type = URI("https://api.example.com/errors/INTERNAL_SERVER_ERROR")
        problemDetail.title = "INTERNAL_SERVER_ERROR"
        problemDetail.setProperty("timestamp", System.currentTimeMillis())
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problemDetail)
    }

    @ExceptionHandler(FileNotFoundException::class)
    fun handleFileNotFound(e: FileNotFoundException): ResponseEntity<ProblemDetail> {
        logger.warn("event=file_not_found fileId={} message={}", e.fileId, e.message)
        val problemDetail = createProblemDetail(
            HttpStatus.NOT_FOUND,
            e.message!!,
            e.errorCode,
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problemDetail)
    }

    @ExceptionHandler(FileShareException::class)
    fun handleFileShareException(e: FileShareException): ResponseEntity<ProblemDetail> {
        logger.warn("event=file_share_error reason={} message={}", e.reason, e.message)
        val problemDetail = createProblemDetail(
            HttpStatus.BAD_REQUEST,
            e.message!!,
            e.errorCode,
        )
        problemDetail.setProperty("reason", e.reason)
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problemDetail)
    }

    @ExceptionHandler(AccessDeniedException::class)
    fun handleAccessDeniedException(e: AccessDeniedException): ResponseEntity<ProblemDetail> {
        logger.warn("event=access_denied message={}", e.message)
        val problemDetail = createProblemDetail(
            HttpStatus.FORBIDDEN,
            e.message ?: "Access denied",
            "ACCESS_DENIED",
        )
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problemDetail)
    }
}