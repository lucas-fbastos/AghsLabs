package io.luck.AghsLabs.exception;

import org.springframework.http.HttpStatus;

/**
 * Decides how the failures of one external provider are returned to our clients. To plug in a new
 * provider, declare a Spring bean that implements this interface; the global handler picks it up.
 */
public interface ExternalApiExceptionMapper {

    boolean supports(ExternalApiException exception);

    MappedError map(ExternalApiException exception);

    /** The message is sent to clients, so it must not contain provider details. */
    record MappedError(HttpStatus status, String message) {
    }
}
