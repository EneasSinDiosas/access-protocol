package io.github.eneassindiosas.accessprotocol.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Translates API errors into consistent HTTP responses.
 */
@RestControllerAdvice(basePackageClasses = GameController.class)
public class ApiExceptionHandler {

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied() {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN,
                "The requested resource is invalid or unavailable."
        );
    }

    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            IllegalArgumentException.class
    })
    public ProblemDetail handleBadRequest() {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "The request contains invalid data."
        );
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleConflict() {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                "The operation is not available in the current game state."
        );
    }
}