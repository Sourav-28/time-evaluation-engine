package timeeval.engine;

import java.util.Objects;
import timeeval.domain.Period;

/** Identifies one wage result: a wage name for one period. */
public record WageKey(String name, Period period) {

    public WageKey {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(period, "period");
        if (name.isBlank()) {
            throw new IllegalArgumentException("wage name must not be blank");
        }
    }
}
