package timeeval.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import timeeval.ValidationException;

class AttendanceIntervalTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);

    @Test
    void createsValidInterval() {
        AttendanceInterval interval =
                new AttendanceInterval(MONDAY, LocalTime.of(7, 0), LocalTime.of(11, 0));

        assertEquals(MONDAY, interval.date());
        assertEquals(LocalTime.of(7, 0), interval.start());
        assertEquals(LocalTime.of(11, 0), interval.end());
    }

    @Test
    void rejectsStartEqualToEnd() {
        assertThrows(ValidationException.class,
                () -> new AttendanceInterval(MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 0)));
    }

    @Test
    void rejectsStartAfterEnd() {
        assertThrows(ValidationException.class,
                () -> new AttendanceInterval(MONDAY, LocalTime.of(12, 0), LocalTime.of(8, 0)));
    }

    @Test
    void rejectsMissingDate() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> new AttendanceInterval(null, LocalTime.of(7, 0), LocalTime.of(11, 0)));

        assertEquals("date is required", e.getMessage());
    }

    @Test
    void rejectsStartWithSeconds() {
        assertThrows(ValidationException.class,
                () -> new AttendanceInterval(MONDAY, LocalTime.of(7, 0, 30), LocalTime.of(11, 0)));
    }

    @Test
    void rejectsEndWithNanoseconds() {
        assertThrows(ValidationException.class,
                () -> new AttendanceInterval(MONDAY, LocalTime.of(7, 0), LocalTime.of(11, 0, 0, 1)));
    }

    @Test
    void durationOfWholeHours() {
        AttendanceInterval interval =
                new AttendanceInterval(MONDAY, LocalTime.of(7, 0), LocalTime.of(11, 0));

        assertEquals(Duration.ofHours(4), interval.duration());
    }

    @Test
    void durationWithMinutePrecision() {
        AttendanceInterval interval =
                new AttendanceInterval(MONDAY, LocalTime.of(7, 47), LocalTime.of(16, 13));

        assertEquals(Duration.ofHours(8).plusMinutes(26), interval.duration());
    }
}
