package it.polito.wa2.userdetailservice.exceptions

import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.net.URI

@RestControllerAdvice
class UserExceptionHandler {

    /**
     * Handles all custom UserExceptions (UserNotFound, EmailAlreadyExists, etc.)
     * and maps them to the correct ProblemDetail.
     */
    @ExceptionHandler(UserException::class)
    fun handleUserException(e: UserException): ProblemDetail {

        // Determine the HTTP Status based on the errorCode
        val status = when (e.errorCode) {
            "USER_NOT_FOUND" -> HttpStatus.NOT_FOUND
            "EMAIL_ALREADY_EXISTS" -> HttpStatus.CONFLICT
            "USER_CONFLICT" -> HttpStatus.CONFLICT
            "USER_BAD_REQUEST" -> HttpStatus.BAD_REQUEST
            // Default for other business errors
            else -> HttpStatus.BAD_REQUEST
        }

        // Create the ProblemDetail object
        val problem = ProblemDetail.forStatusAndDetail(status, e.message)

        // Use the errorCode to set the "type" URI, as per RFC 7807
        problem.type = URI.create("/problems/${e.errorCode.lowercase()}")
        problem.title = e.errorCode.replace("_", " ").split(' ')
            .joinToString(" ") { it.capitalize() }

        // You can also add the code as a custom property if you want
        problem.setProperty("errorCode", e.errorCode)

        return problem
    }

    /**
     * Handles validation exceptions (@Valid) from DTOs.
     */
    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidationExceptions(e: MethodArgumentNotValidException): ProblemDetail {
        val problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST)
        problem.title = "Validation Failed"
        problem.type = URI.create("/problems/validation-failed")

        val errors = e.bindingResult.fieldErrors.associate {
            it.field to it.defaultMessage
        }
        problem.setProperty("errors", errors)

        return problem
    }
}