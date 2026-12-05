package timeeval.domain;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import timeeval.Require;
import timeeval.ValidationException;

/**
 * Calendar and planning information for one date.
 * The expected window is optional when no working time is expected.
 */
public record DayInfo(
        LocalDate date,
        DayOfWeek weekday,
        Boolean publicHoliday,
        Duration expectedDuration,
        TimeWindow expectedWindow) {

    public DayInfo {
        Require.present(date, "date");
        Require.present(weekday, "weekday");
        Require.present(publicHoliday, "publicHoliday");
        Require.nonNegativeMinutes(expectedDuration, "expectedDuration");
        if (weekday != date.getDayOfWeek()) {
            throw new ValidationException("day " + date + ": weekday " + weekday
                    + " does not match the date, which is a " + date.getDayOfWeek());
        }
        if (!expectedDuration.isZero() && expectedWindow == null) {
            throw new ValidationException("day " + date
                    + ": expectedWindow is required when expectedDuration is positive");
        }
    }
}
