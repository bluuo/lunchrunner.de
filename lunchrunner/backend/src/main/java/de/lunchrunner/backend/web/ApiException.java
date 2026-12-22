package de.lunchrunner.backend.web;

import org.springframework.http.HttpStatus;

/** Fachlicher Fehler mit HTTP-Status und deutscher Meldung für die Oberfläche. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
