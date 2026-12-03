package com.fixforward.document.service;

import org.springframework.http.HttpStatus;

/** Safe, non-sensitive representation of an internal AI Service call failure. */
public class AiServiceCallException extends RuntimeException {
    private final HttpStatus status;

    public AiServiceCallException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public AiServiceCallException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
