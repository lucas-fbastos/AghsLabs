package io.luck.AghsLabs.exception;

/** The calls left to a data provider are kept for the rest of the app. */
public class QuotaReservedException extends RuntimeException {
    public QuotaReservedException(String message) {
        super(message);
    }
}
