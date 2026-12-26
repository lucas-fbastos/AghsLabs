package io.luck.AghsLabs.resource.exceptions;

import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.exception.ExternalApiExceptionMapper;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaExceptionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ResourceExceptionHandlerTest {

    private final ResourceExceptionHandler handler = new ResourceExceptionHandler(
            List.of(new OpenDotaExceptionMapper(), new OtherProviderMapper()));

    @Test
    void eachProviderUsesItsOwnMapper() {
        var openDota = handler.externalApiError(new OpenDotaException("limit", HttpStatus.TOO_MANY_REQUESTS));
        var other = handler.externalApiError(new OtherProviderException());

        assertEquals(HttpStatus.BAD_GATEWAY, openDota.getStatusCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, other.getStatusCode());
        assertEquals("Try later", other.getBody().getMessage());
    }

    @Test
    void providerWithoutMapperFallsBackToBadGateway() {
        var response = handler.externalApiError(new ExternalApiException("internal detail"));

        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
        assertEquals("An external service is currently unavailable", response.getBody().getMessage());
    }

    private static class OtherProviderException extends ExternalApiException {
        OtherProviderException() {
            super("limit", HttpStatus.TOO_MANY_REQUESTS, null);
        }
    }

    private static class OtherProviderMapper implements ExternalApiExceptionMapper {
        @Override
        public boolean supports(ExternalApiException exception) {
            return exception instanceof OtherProviderException;
        }

        @Override
        public MappedError map(ExternalApiException exception) {
            return new MappedError(HttpStatus.SERVICE_UNAVAILABLE, "Try later");
        }
    }
}
