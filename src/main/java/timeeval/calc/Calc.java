package timeeval.calc;

import java.time.Duration;
import java.util.Optional;
import timeeval.domain.Period;
import timeeval.engine.EvaluationContext;

/** A calculation that produces a wage amount for one period. */
public sealed interface Calc permits Attendance, OutsideWindow, Ref, Sum, Excess, Subtract {

    /** Returns the calculated amount, or empty if the result is skipped for this period. */
    Optional<Duration> evaluate(Period period, EvaluationContext context);
}
