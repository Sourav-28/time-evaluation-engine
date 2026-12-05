package timeeval.rules;

import java.time.DayOfWeek;
import java.util.List;
import timeeval.Require;
import timeeval.ValidationException;
import timeeval.domain.DayInfo;

/**
 * Restricts a DAY rule to matching days. Absent fields impose no restriction;
 * listed weekdays are alternatives, and both fields must match when present.
 */
public record Condition(List<DayOfWeek> weekdays, Boolean publicHoliday) {

    public Condition {
        if (weekdays != null) {
            weekdays = Require.presentElements(weekdays, "weekdays");
            if (weekdays.isEmpty()) {
                throw new ValidationException("weekdays must not be empty");
            }
        }
    }

    public boolean matches(DayInfo day) {
        return (weekdays == null || weekdays.contains(day.weekday()))
                && (publicHoliday == null || publicHoliday.equals(day.publicHoliday()));
    }
}
