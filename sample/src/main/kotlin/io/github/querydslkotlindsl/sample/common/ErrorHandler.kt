package io.github.querydslkotlindsl.sample.common

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

class NotFoundException(what: String) : RuntimeException("$what not found")

data class ErrorResponse(val message: String?)

/** Domain rule violations: bad input -> 400, not allowed in the current state -> 409. */
@RestControllerAdvice
class ErrorHandler {
    @ExceptionHandler
    fun notFound(e: NotFoundException) = ResponseEntity.status(HttpStatus.NOT_FOUND).body(ErrorResponse(e.message))

    @ExceptionHandler
    fun badRequest(e: IllegalArgumentException) = ResponseEntity.badRequest().body(ErrorResponse(e.message))

    @ExceptionHandler
    fun conflict(e: IllegalStateException) = ResponseEntity.status(HttpStatus.CONFLICT).body(ErrorResponse(e.message))
}
