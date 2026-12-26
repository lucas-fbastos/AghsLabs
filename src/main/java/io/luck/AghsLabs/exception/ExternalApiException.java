package io.luck.AghsLabs.exception;

import lombok.Getter;
import org.springframework.http.HttpStatusCode;

/**
 * Base type for failures of any external provider. Each provider throws its own subclass, which an
 * {@link ExternalApiExceptionMapper} turns into the response of this API.
 */
@Getter
public class ExternalApiException extends RuntimeException{

    private final HttpStatusCode statusCode;

    public ExternalApiException(String message) {
        this(message, null, null);
    }

    public ExternalApiException(String message, Throwable cause) {
        this(message, null, cause);
    }

    public ExternalApiException(String message, HttpStatusCode statusCode, Throwable cause) {
        super(message,cause);
        this.statusCode = statusCode;
    }

}
