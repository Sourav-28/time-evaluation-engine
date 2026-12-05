package timeeval.domain;

import java.time.Duration;
import java.util.Objects;

/** A calculated wage: a named, non-negative amount of time for one period. */
public record Wage(String name, Period period, Duration amount) {

    public Wage {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(period, "period");
        requireValidAmount(amount);
        if (name.isBlank()) {
            throw new IllegalArgumentException("wage name must not be blank");
        }
    }

    /** Returns the amount if it is a non-negative whole number of minutes. */
    public static Duration requireValidAmount(Duration amount) {
        Objects.requireNonNull(amount, "amount");
        if (amount.isNegative() || amount.toSecondsPart() != 0 || amount.toNanosPart() != 0) {
            throw new IllegalArgumentException(
                    "wage amount must be a non-negative whole number of minutes: " + amount);
        }
        return amount;
    }
}
