package io.luck.AghsLabs.providers.opendota.exception;

import io.luck.AghsLabs.exception.ExternalApiException;
import org.springframework.http.HttpStatusCode;

public class OpenDotaException extends ExternalApiException {

    public OpenDotaException(String message, HttpStatusCode statusCode) {
        super(message, statusCode, null);
    }

    public OpenDotaException(String message, Throwable cause) {
        super(message, cause);
    }
}
