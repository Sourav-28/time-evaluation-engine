package timeeval.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import timeeval.ValidationException;

class TimeWindowTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final TimeWindow OFFICE_HOURS =
            new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0));

    private static AttendanceInterval interval(int startHour, int startMinute, int endHour, int endMinute) {
        return new AttendanceInterval(
                MONDAY, LocalTime.of(startHour, startMinute), LocalTime.of(endHour, endMinute));
    }

    private static AttendanceInterval interval(int startHour, int endHour) {
        return interval(startHour, 0, endHour, 0);
    }

    @Test
    void createsValidWindow() {
        TimeWindow window = new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0));

        assertEquals(LocalTime.of(8, 0), window.start());
        assertEquals(LocalTime.of(17, 0), window.end());
    }

    @Test
    void rejectsStartEqualToEnd() {
        assertThrows(ValidationException.class,
                () -> new TimeWindow(LocalTime.of(8, 0), LocalTime.of(8, 0)));
    }

    @Test
    void rejectsStartAfterEnd() {
        assertThrows(ValidationException.class,
                () -> new TimeWindow(LocalTime.of(17, 0), LocalTime.of(8, 0)));
    }

    @Test
    void rejectsTimesWithSeconds() {
        assertThrows(ValidationException.class,
                () -> new TimeWindow(LocalTime.of(8, 0, 15), LocalTime.of(17, 0)));
        assertThrows(ValidationException.class,
                () -> new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0, 0, 500)));
    }

    @Test
    void overlapOfIntervalEntirelyInside() {
        assertEquals(Duration.ofHours(3), OFFICE_HOURS.overlap(interval(9, 12)));
    }

    @Test
    void overlapOfIntervalPartiallyBefore() {
        assertEquals(Duration.ofHours(3), OFFICE_HOURS.overlap(interval(7, 11)));
    }

    @Test
    void overlapOfIntervalPartiallyAfter() {
        assertEquals(Duration.ofHours(2), OFFICE_HOURS.overlap(interval(15, 18)));
    }

    @Test
    void overlapOfIntervalCompletelyBefore() {
        assertEquals(Duration.ZERO, OFFICE_HOURS.overlap(interval(5, 7)));
    }

    @Test
    void overlapOfIntervalCompletelyAfter() {
        assertEquals(Duration.ZERO, OFFICE_HOURS.overlap(interval(18, 20)));
    }

    @Test
    void overlapOfIntervalSpanningBothBoundaries() {
        assertEquals(Duration.ofHours(9), OFFICE_HOURS.overlap(interval(7, 18)));
    }

    @Test
    void overlapOfIntervalTouchingStart() {
        assertEquals(Duration.ZERO, OFFICE_HOURS.overlap(interval(6, 8)));
    }

    @Test
    void overlapOfIntervalTouchingEnd() {
        assertEquals(Duration.ZERO, OFFICE_HOURS.overlap(interval(17, 18)));
    }

    @Test
    void overlapOfIntervalMatchingWindow() {
        assertEquals(Duration.ofHours(9), OFFICE_HOURS.overlap(interval(8, 17)));
    }

    @Test
    void overlapWithMinutePrecision() {
        TimeWindow window = new TimeWindow(LocalTime.of(8, 15), LocalTime.of(16, 45));

        assertEquals(Duration.ofHours(3).plusMinutes(58), window.overlap(interval(7, 47, 12, 13)));
    }
}
