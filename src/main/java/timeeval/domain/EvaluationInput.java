package timeeval.domain;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import timeeval.Require;
import timeeval.ValidationException;

/** The complete evaluation input: daily information and attendance intervals. */
public record EvaluationInput(List<DayInfo> days, List<AttendanceInterval> intervals) {

    public EvaluationInput {
        days = Require.presentElements(days, "days");
        intervals = Require.presentElements(intervals, "intervals");

        Set<LocalDate> dates = new HashSet<>();
        for (DayInfo day : days) {
            if (!dates.add(day.date())) {
                throw new ValidationException("duplicate day information for " + day.date());
            }
        }
        for (AttendanceInterval interval : intervals) {
            if (!dates.contains(interval.date())) {
                throw new ValidationException(
                        "interval on " + interval.date() + " has no day information");
            }
        }
    }
}
