package io.luck.AghsLabs.resource.exceptions;


import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.exception.ExternalApiExceptionMapper;
import io.luck.AghsLabs.exception.ExternalApiExceptionMapper.MappedError;
import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.exception.QuotaReservedException;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

@ControllerAdvice
public class ResourceExceptionHandler {

    private static final Logger LOGGER = Logger.getLogger(ResourceExceptionHandler.class.getName());
    private static final MappedError PROVIDER_UNAVAILABLE =
            new MappedError(HttpStatus.BAD_GATEWAY, "An external service is currently unavailable");

    private final List<ExternalApiExceptionMapper> externalApiExceptionMappers;

    public ResourceExceptionHandler(List<ExternalApiExceptionMapper> externalApiExceptionMappers) {
        this.externalApiExceptionMappers = externalApiExceptionMappers;
    }

    @ExceptionHandler(ExternalApiException.class)
    public ResponseEntity<StandardError> externalApiError(ExternalApiException e){
        MappedError mapped = externalApiExceptionMappers.stream()
                .filter(mapper -> mapper.supports(e))
                .findFirst()
                .map(mapper -> mapper.map(e))
                .orElse(PROVIDER_UNAVAILABLE);
        return externalError(mapped, e);
    }

    // For example, a provider response that could not be read.
    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<StandardError> restClientError(RestClientException e){
        return externalError(PROVIDER_UNAVAILABLE, e);
    }

    private ResponseEntity<StandardError> externalError(MappedError mapped, RuntimeException e) {
        // The provider details stay in the log; clients only get the mapped message.
        if (mapped.status().is5xxServerError()) LOGGER.log(Level.SEVERE, e.getMessage(), e);
        else LOGGER.warning(e.getMessage());
        StandardError error = new StandardError(mapped.status().value(), mapped.message(), System.currentTimeMillis());
        return ResponseEntity.status(mapped.status()).body(error);
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<StandardError> badRequest(BadRequestException e){
        StandardError error = new StandardError(HttpStatus.BAD_REQUEST.value(), e.getMessage(), System.currentTimeMillis());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    @ExceptionHandler(QuotaReservedException.class)
    public ResponseEntity<StandardError> quotaReserved(QuotaReservedException e){
        StandardError error = new StandardError(HttpStatus.TOO_MANY_REQUESTS.value(), e.getMessage(), System.currentTimeMillis());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(error);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<StandardError> resourceNotFound(ResourceNotFoundException e){
        StandardError error = new StandardError(HttpStatus.NOT_FOUND.value(), e.getMessage(), System.currentTimeMillis());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<StandardError> entityNotFound(EntityNotFoundException e){
        StandardError error = new StandardError(HttpStatus.NOT_FOUND.value(),e.getMessage(),System.currentTimeMillis());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
    }
}
