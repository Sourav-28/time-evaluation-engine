package timeeval.calc;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import timeeval.Require;
import timeeval.ValidationException;
import timeeval.domain.Period;
import timeeval.engine.EvaluationContext;

/**
 * Another wage reduced by one or more deductions, never below zero.
 * Skipped deductions count as zero; a skipped base result stays skipped.
 */
public record Subtract(String from, List<String> minus) implements Calc {

    public Subtract {
        Require.nonBlank(from, "from");
        minus = Require.presentElements(minus, "minus");
        if (minus.isEmpty()) {
            throw new ValidationException("minus must not be empty");
        }
        for (int i = 0; i < minus.size(); i++) {
            Require.nonBlank(minus.get(i), "minus[" + i + "]");
        }
    }

    @Override
    public Optional<Duration> evaluate(Period period, EvaluationContext context) {
        Duration deductions = minus.stream()
                .map(name -> context.lookup(name, period).orElse(Duration.ZERO))
                .reduce(Duration.ZERO, Duration::plus);
        return context.lookup(from, period).map(value -> {
            Duration remaining = value.minus(deductions);
            return remaining.isNegative() ? Duration.ZERO : remaining;
        });
    }

    @Override
    public List<String> references() {
        return Stream.concat(Stream.of(from), minus.stream()).toList();
    }
}
