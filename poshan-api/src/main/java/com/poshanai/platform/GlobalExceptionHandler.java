package com.poshanai.platform;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * One error format for the whole API: RFC 9457 problem details. Domain failures are translated to HTTP
 * here and nowhere else; standard MVC errors are handled by the base class; anything unexpected becomes a
 * 500 that reveals nothing about the cause.
 */
@Slf4j
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(DomainException.class)
    ProblemDetail domainFailure(DomainException failure) {
        return ProblemDetail.forStatusAndDetail(statusOf(failure), failure.getMessage());
    }

    /** Two people changed the same row at once: the second one is told to look again. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail changedMeanwhile(OptimisticLockingFailureException failure) {
        log.warn("Concurrent change refused: {}", failure.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "This was changed by someone else a moment ago. Reload and try again.");
    }

    /** A unique rule in the database caught two changes made at the same moment: the second one tries again. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail changedAtTheSameMoment(DataIntegrityViolationException failure) {
        log.warn("A database rule refused a change: {}", failure.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "This was changed at the same moment by someone else. Reload and try again.");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception exception) {
        log.error("Unhandled exception", exception);
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong. Please try again.");
    }

    private static HttpStatus statusOf(DomainException failure) {
        return switch (failure) {
            case AuthenticationRequiredException ignored -> HttpStatus.UNAUTHORIZED;
            case InvalidInputException ignored -> HttpStatus.BAD_REQUEST;
            case ResourceNotFoundException ignored -> HttpStatus.NOT_FOUND;
            case OperationNotAllowedException ignored -> HttpStatus.FORBIDDEN;
            case BusinessRuleViolationException ignored -> HttpStatus.CONFLICT;
            case ExternalServiceException ignored -> HttpStatus.BAD_GATEWAY;
            case TooManyRequestsException ignored -> HttpStatus.TOO_MANY_REQUESTS;
        };
    }
}
