package io.luck.AghsLabs.providers.opendota.exception;

import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.exception.ExternalApiExceptionMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class OpenDotaExceptionMapper implements ExternalApiExceptionMapper {

    @Override
    public boolean supports(ExternalApiException exception) {
        return exception instanceof OpenDotaException;
    }

    @Override
    public MappedError map(ExternalApiException exception) {
        if (HttpStatus.NOT_FOUND.equals(exception.getStatusCode())) {
            return new MappedError(HttpStatus.NOT_FOUND, "The requested resource was not found");
        }
        // 401, 5xx, any other rejection and connection failures are not the client's fault.
        return new MappedError(HttpStatus.BAD_GATEWAY, "Game data is currently unavailable");
    }
}
