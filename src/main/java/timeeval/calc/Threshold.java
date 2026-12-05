package timeeval.calc;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import timeeval.Require;
import timeeval.ValidationException;
import timeeval.domain.Period;
import timeeval.engine.EvaluationContext;

/**
 * Threshold of an {@link Excess} calculation: either a fixed duration or, when
 * {@code fixed} is null, the expected working duration of the evaluated period.
 */
public record Threshold(Duration fixed) {

    public static final Threshold EXPECTED = new Threshold(null);
    private static final String EXPECTED_KEYWORD = "EXPECTED";

    @JsonCreator(mode = JsonCreator.Mode.DISABLED)
    public Threshold {
        if (fixed != null) {
            Require.nonNegativeMinutes(fixed, "threshold");
        }
    }

    /** Parses {@code EXPECTED} or an ISO-8601 duration such as {@code PT8H}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static Threshold parse(String text) {
        Require.present(text, "threshold");
        if (text.equals(EXPECTED_KEYWORD)) {
            return EXPECTED;
        }
        try {
            return new Threshold(Duration.parse(text));
        } catch (DateTimeParseException e) {
            throw new ValidationException(
                    "threshold must be EXPECTED or an ISO-8601 duration such as PT8H: " + text);
        }
    }

    public boolean isExpected() {
        return fixed == null;
    }

    /** Returns the threshold amount for the period. */
    public Duration resolve(Period period, EvaluationContext context) {
        return isExpected() ? context.expectedDuration(period) : fixed;
    }
}
