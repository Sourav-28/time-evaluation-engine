package timeeval.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import timeeval.ValidationException;

class DayInfoTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final LocalDate EASTER_SUNDAY = LocalDate.of(2027, 3, 28);
    private static final TimeWindow OFFICE_HOURS =
            new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0));

    @Test
    void createsWorkingDay() {
        DayInfo day = new DayInfo(MONDAY, DayOfWeek.MONDAY, false, Duration.ofHours(8), OFFICE_HOURS);

        assertEquals(Duration.ofHours(8), day.expectedDuration());
        assertEquals(OFFICE_HOURS, day.expectedWindow());
    }

    @Test
    void createsUnscheduledDayWithoutWindow() {
        DayInfo day = new DayInfo(EASTER_SUNDAY, DayOfWeek.SUNDAY, true, Duration.ZERO, null);

        assertNull(day.expectedWindow());
    }

    @Test
    void acceptsWindowOnUnscheduledDay() {
        DayInfo day = new DayInfo(EASTER_SUNDAY, DayOfWeek.SUNDAY, true, Duration.ZERO, OFFICE_HOURS);

        assertEquals(OFFICE_HOURS, day.expectedWindow());
    }

    @Test
    void acceptsExpectedDurationLongerThanWindow() {
        DayInfo day = new DayInfo(MONDAY, DayOfWeek.MONDAY, false, Duration.ofHours(10), OFFICE_HOURS);

        assertEquals(Duration.ofHours(10), day.expectedDuration());
    }

    @Test
    void rejectsWeekdayNotMatchingDate() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> new DayInfo(MONDAY, DayOfWeek.SUNDAY, false, Duration.ofHours(8), OFFICE_HOURS));

        assertTrue(e.getMessage().contains("MONDAY"), e.getMessage());
    }

    @Test
    void rejectsMissingPublicHoliday() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> new DayInfo(MONDAY, DayOfWeek.MONDAY, null, Duration.ofHours(8), OFFICE_HOURS));

        assertEquals("publicHoliday is required", e.getMessage());
    }

    @Test
    void rejectsMissingExpectedDuration() {
        assertThrows(ValidationException.class,
                () -> new DayInfo(MONDAY, DayOfWeek.MONDAY, false, null, OFFICE_HOURS));
    }

    @Test
    void rejectsNegativeExpectedDuration() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> new DayInfo(MONDAY, DayOfWeek.MONDAY, false, Duration.ofHours(-1), OFFICE_HOURS));

        assertTrue(e.getMessage().contains("must not be negative"), e.getMessage());
    }

    @Test
    void rejectsExpectedDurationWithSeconds() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> new DayInfo(MONDAY, DayOfWeek.MONDAY, false,
                        Duration.ofHours(8).plusSeconds(30), OFFICE_HOURS));

        assertTrue(e.getMessage().contains("whole number of minutes"), e.getMessage());
    }

    @Test
    void rejectsExpectedDurationWithNanoseconds() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> new DayInfo(MONDAY, DayOfWeek.MONDAY, false,
                        Duration.ofHours(8).plusNanos(1), OFFICE_HOURS));

        assertTrue(e.getMessage().contains("whole number of minutes"), e.getMessage());
    }

    @Test
    void rejectsPositiveExpectedDurationWithoutWindow() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> new DayInfo(MONDAY, DayOfWeek.MONDAY, false, Duration.ofHours(8), null));

        assertTrue(e.getMessage().contains("expectedWindow is required"), e.getMessage());
    }
}
