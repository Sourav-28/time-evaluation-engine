package timeeval.calc;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import timeeval.Require;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.engine.EvaluationContext;

/**
 * Sum of the daily results of another wage over a week or month.
 * Skipped days count as zero.
 */
public record Sum(String of) implements Calc {

    public Sum {
        Require.nonBlank(of, "of");
    }

    @Override
    public Optional<Duration> evaluate(Period period, EvaluationContext context) {
        if (period.type() == PeriodType.DAY) {
            throw new IllegalStateException("sum requires a WEEK or MONTH period: " + period);
        }
        return Optional.of(context.lookupDays(of, period).stream()
                .flatMap(Optional::stream)
                .reduce(Duration.ZERO, Duration::plus));
    }

    @Override
    public List<String> references() {
        return List.of(of);
    }

    @Override
    public boolean supports(PeriodType rulePeriod) {
        return rulePeriod != PeriodType.DAY;
    }

    @Override
    public PeriodType referencePeriod(PeriodType rulePeriod) {
        return PeriodType.DAY;
    }
}
