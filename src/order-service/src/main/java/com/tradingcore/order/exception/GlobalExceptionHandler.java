package com.tradingcore.order.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpClientErrorException;

import java.net.URI;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleOrderNotFound(OrderNotFoundException ex, HttpServletRequest request) {
        ProblemDetail pd = new ProblemDetail(
                URI.create("https://tradingcore.io/errors/not-found"),
                "Not Found",
                404,
                ex.getMessage(),
                URI.create(request.getRequestURI())
        );
        return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

    @ExceptionHandler(HttpClientErrorException.class)
    public ResponseEntity<ProblemDetail> handleUpstreamError(HttpClientErrorException ex, HttpServletRequest request) {
        ProblemDetail pd = new ProblemDetail(
                URI.create("https://tradingcore.io/errors/upstream-error"),
                "Upstream Service Error",
                ex.getStatusCode().value(),
                "Account service returned: " + ex.getResponseBodyAsString(),
                URI.create(request.getRequestURI())
        );
        return ResponseEntity.status(ex.getStatusCode()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> handleBadRequest(IllegalArgumentException ex, HttpServletRequest request) {
        ProblemDetail pd = new ProblemDetail(
                URI.create("https://tradingcore.io/errors/bad-request"),
                "Bad Request",
                400,
                ex.getMessage(),
                URI.create(request.getRequestURI())
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadableBody(HttpServletRequest request) {
        return handleBadRequest(new IllegalArgumentException("Malformed JSON or invalid field type"), request);
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<ProblemDetail> handleInvalidParameter(HttpServletRequest request) {
        return handleBadRequest(new IllegalArgumentException("Invalid or missing request parameter"), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("Validation failed");
        ProblemDetail pd = new ProblemDetail(
                URI.create("https://tradingcore.io/errors/bad-request"),
                "Bad Request",
                400,
                detail,
                URI.create(request.getRequestURI())
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleGeneral(Exception ex, HttpServletRequest request) {
        if (ex instanceof ErrorResponse error) {
            var problem = error.getBody();
            problem.setInstance(URI.create(request.getRequestURI()));
            return ResponseEntity.status(error.getStatusCode())
                    .headers(error.getHeaders())
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problem);
        }

        ProblemDetail pd = new ProblemDetail(
                URI.create("https://tradingcore.io/errors/internal-error"),
                "Internal Server Error",
                500,
                "Unexpected server error",
                URI.create(request.getRequestURI())
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }
}
