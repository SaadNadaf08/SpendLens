package dev.spendlens.common;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.context.request.WebRequest;

@RestControllerAdvice
class Errors extends ResponseEntityExceptionHandler {
    record Problem(String error, String message) {}

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                              HttpStatusCode status, WebRequest request) {
        var code = HttpStatus.valueOf(status.value());
        String message = ex instanceof ResponseStatusException e ? e.getReason() : code.getReasonPhrase();
        return new ResponseEntity<>(new Problem(code.name(), message), headers, status);
    }
}
