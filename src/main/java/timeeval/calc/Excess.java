package timeeval.calc;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import timeeval.Require;
import timeeval.domain.Period;
import timeeval.engine.EvaluationContext;

/** The amount by which another wage exceeds a threshold, never below zero. */
public record Excess(String of, Threshold threshold) implements Calc {

    public Excess {
        Require.nonBlank(of, "of");
        Require.present(threshold, "threshold");
    }

    @Override
    public Optional<Duration> evaluate(Period period, EvaluationContext context) {
        Duration limit = threshold.resolve(period, context);
        return context.lookup(of, period)
                .map(value -> value.compareTo(limit) > 0 ? value.minus(limit) : Duration.ZERO);
    }

    @Override
    public List<String> references() {
        return List.of(of);
    }
}
