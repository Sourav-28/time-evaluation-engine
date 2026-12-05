package timeeval.domain;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import timeeval.Require;
import timeeval.ValidationException;

/** One continuous block of attendance within a single date. */
public record AttendanceInterval(LocalDate date, LocalTime start, LocalTime end) {

    public AttendanceInterval {
        Require.present(date, "date");
        Require.wholeMinute(start, "start");
        Require.wholeMinute(end, "end");
        if (!start.isBefore(end)) {
            throw new ValidationException(
                    "interval on " + date + ": start " + start + " must be before end " + end);
        }
    }

    public Duration duration() {
        return Duration.between(start, end);
    }
}
