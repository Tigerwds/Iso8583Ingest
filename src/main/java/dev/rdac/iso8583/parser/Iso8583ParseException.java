package dev.rdac.iso8583.parser;

/**
 * Thrown when an ISO 8583 message cannot be parsed because the input is malformed.
 *
 * <p>Distinct from {@link IllegalArgumentException}, which signals a programming
 * error — constructing a value object with invalid components. This one means the
 * data received was bad.
 */
public class Iso8583ParseException extends RuntimeException {
    public Iso8583ParseException(String message) {
        super(message);
    }

    public Iso8583ParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
