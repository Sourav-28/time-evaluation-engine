package timeeval.calc;

import java.time.Duration;
import java.util.Optional;
import timeeval.domain.AttendanceInterval;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.engine.EvaluationContext;

/** Total attendance of a day: the sum of its interval durations, excluding gaps. */
public record Attendance() implements Calc {

    @Override
    public Optional<Duration> evaluate(Period period, EvaluationContext context) {
        return Optional.of(context.intervals(period).stream()
                .map(AttendanceInterval::duration)
                .reduce(Duration.ZERO, Duration::plus));
    }

    @Override
    public boolean supports(PeriodType rulePeriod) {
        return rulePeriod == PeriodType.DAY;
    }
}
