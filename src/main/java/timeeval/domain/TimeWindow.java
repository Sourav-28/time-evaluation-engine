package timeeval.domain;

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
}
