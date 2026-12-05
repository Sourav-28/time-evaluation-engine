package timeeval;

import java.time.Duration;
import java.time.LocalTime;
import java.util.List;

/** Validation helpers used by constructors of input and configuration types. */
public final class Require {

    private Require() {
    }

    public static <T> T present(T value, String field) {
        if (value == null) {
            throw new ValidationException(field + " is required");
        }
        return value;
    }

    public static String nonBlank(String value, String field) {
        present(value, field);
        if (value.isBlank()) {
            throw new ValidationException(field + " must not be blank");
        }
        return value;
    }

    /**
     * Requires a list without null elements and returns an unmodifiable copy of it.
     */
    public static <T> List<T> presentElements(List<T> values, String field) {
        present(values, field);
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) == null) {
                throw new ValidationException(field + "[" + i + "] must not be null");
            }
        }
        return List.copyOf(values);
    }

    public static Duration nonNegativeMinutes(Duration value, String field) {
        present(value, field);
        if (value.isNegative()) {
            throw new ValidationException(field + " must not be negative: " + value);
        }
        if (value.toSecondsPart() != 0 || value.toNanosPart() != 0) {
            throw new ValidationException(field + " must be a whole number of minutes: " + value);
        }
        return value;
    }

    public static LocalTime wholeMinute(LocalTime value, String field) {
        present(value, field);
        if (value.getSecond() != 0 || value.getNano() != 0) {
            throw new ValidationException(field + " must not contain seconds: " + value);
        }
        return value;
    }
}
