package timeeval.calc;

import java.time.Duration;
import java.util.Optional;
import timeeval.domain.AttendanceInterval;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.domain.TimeWindow;
import timeeval.engine.EvaluationContext;

/** Attendance of a day outside its expected window; all attendance if the day has no window. */
public record OutsideWindow() implements Calc {

    @Override
    public Optional<Duration> evaluate(Period period, EvaluationContext context) {
        TimeWindow window = context.day(period).expectedWindow();
        Duration outside = Duration.ZERO;
        for (AttendanceInterval interval : context.intervals(period)) {
            Duration inside = window == null ? Duration.ZERO : window.overlap(interval);
            outside = outside.plus(interval.duration().minus(inside));
        }
        return Optional.of(outside);
    }

    @Override
    public boolean supports(PeriodType rulePeriod) {
        return rulePeriod == PeriodType.DAY;
    }
}
