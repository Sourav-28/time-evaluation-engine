package timeeval;

/**
 * Signals invalid input data or rule configuration supplied by the user,
 * as opposed to an internal programming error.
 */
public final class ValidationException extends RuntimeException {

    public ValidationException(String message) {
        super(message);
    }
}
