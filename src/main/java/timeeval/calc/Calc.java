package timeeval.calc;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.engine.EvaluationContext;

/**
 * A calculation that produces a wage amount for one period.
 * Implementations override the default reference and period rules where they differ.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Attendance.class, name = "attendance"),
        @JsonSubTypes.Type(value = OutsideWindow.class, name = "outsideWindow"),
        @JsonSubTypes.Type(value = Ref.class, name = "ref"),
        @JsonSubTypes.Type(value = Sum.class, name = "sum"),
        @JsonSubTypes.Type(value = Excess.class, name = "excess"),
        @JsonSubTypes.Type(value = Subtract.class, name = "subtract")})
public sealed interface Calc permits Attendance, OutsideWindow, Ref, Sum, Excess, Subtract {

    /** Returns the calculated amount, or empty if the result is skipped for this period. */
    Optional<Duration> evaluate(Period period, EvaluationContext context);

    /** Returns the names of the wages this calculation reads. */
    default List<String> references() {
        return List.of();
    }

    /** Returns whether a rule of the given period may use this calculation. */
    default boolean supports(PeriodType rulePeriod) {
        return true;
    }

    /** Returns the period that referenced wages must have for a rule of the given period. */
    default PeriodType referencePeriod(PeriodType rulePeriod) {
        return rulePeriod;
    }
}
