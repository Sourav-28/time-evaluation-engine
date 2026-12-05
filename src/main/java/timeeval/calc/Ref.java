package timeeval.calc;

import java.time.Duration;
import java.util.Optional;
import timeeval.Require;
import timeeval.domain.Period;
import timeeval.engine.EvaluationContext;

/** The result of another wage for the same period. */
public record Ref(String of) implements Calc {

    public Ref {
        Require.nonBlank(of, "of");
    }

    @Override
    public Optional<Duration> evaluate(Period period, EvaluationContext context) {
        return context.lookup(of, period);
    }
}
