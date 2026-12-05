package timeeval.domain;

import java.time.Duration;
import java.time.LocalTime;
import timeeval.Require;
import timeeval.ValidationException;

/** The expected working time window of a day. */
public record TimeWindow(LocalTime start, LocalTime end) {

    public TimeWindow {
        Require.wholeMinute(start, "start");
        Require.wholeMinute(end, "end");
        if (!start.isBefore(end)) {
            throw new ValidationException(
                    "expected window: start " + start + " must be before end " + end);
        }
    }

    /** Returns how much of the interval falls inside this window; zero if they do not overlap. */
    public Duration overlap(AttendanceInterval interval) {
        LocalTime overlapStart = interval.start().isAfter(start) ? interval.start() : start;
        LocalTime overlapEnd = interval.end().isBefore(end) ? interval.end() : end;
        return overlapStart.isBefore(overlapEnd)
                ? Duration.between(overlapStart, overlapEnd)
                : Duration.ZERO;
    }
}
