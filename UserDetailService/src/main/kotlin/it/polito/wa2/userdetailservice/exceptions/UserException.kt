package it.polito.wa2.userdetailservice.exceptions

import java.util.UUID

/**
 * Base exception for all business logic errors in the UserDetailService.
 *
 * @param message The human-readable error message.
 * @param errorCode A unique, machine-readable code for this error type.
 * @param cause The optional wrapped exception.
 */
open class UserException(
    message: String,
    val errorCode: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)

/**
 * Thrown when a User entity cannot be found by its ID.
 */
class UserNotFoundException(val userId: UUID) : UserException(
    message = "User with id $userId not found",
    errorCode = "USER_NOT_FOUND"
)

/**
 * Thrown when attempting to create a user with an email
 * that already exists in the database.
 */
class EmailAlreadyExistsException(val email: String) : UserException(
    message = "User with email $email already exists",
    errorCode = "EMAIL_ALREADY_EXISTS"
)