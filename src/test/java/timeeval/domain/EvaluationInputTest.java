package timeeval.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import timeeval.ValidationException;

class EvaluationInputTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 15);
    private static final TimeWindow OFFICE_HOURS =
            new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0));

    private static DayInfo workingDay(LocalDate date) {
        return new DayInfo(date, date.getDayOfWeek(), false, Duration.ofHours(8), OFFICE_HOURS);
    }

    private static AttendanceInterval interval(LocalDate date, int startHour, int endHour) {
        return new AttendanceInterval(date, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
    }

    @Test
    void createsValidInput() {
        EvaluationInput input = new EvaluationInput(
                List.of(workingDay(MONDAY), workingDay(TUESDAY)),
                List.of(interval(MONDAY, 7, 11), interval(MONDAY, 12, 16), interval(TUESDAY, 8, 12)));

        assertEquals(2, input.days().size());
        assertEquals(3, input.intervals().size());
    }

    @Test
    void acceptsDaysWithoutIntervals() {
        EvaluationInput input = new EvaluationInput(List.of(workingDay(MONDAY)), List.of());

        assertTrue(input.intervals().isEmpty());
    }

    @Test
    void rejectsDuplicateDayInformation() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> new EvaluationInput(List.of(workingDay(MONDAY), workingDay(MONDAY)), List.of()));

        assertTrue(e.getMessage().contains("duplicate day information"), e.getMessage());
    }

    @Test
    void rejectsIntervalWithoutDayInformation() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> new EvaluationInput(List.of(workingDay(MONDAY)), List.of(interval(TUESDAY, 8, 12))));

        assertTrue(e.getMessage().contains("has no day information"), e.getMessage());
    }

    @Test
    void rejectsMissingLists() {
        assertThrows(ValidationException.class,
                () -> new EvaluationInput(null, List.of()));
        assertThrows(ValidationException.class,
                () -> new EvaluationInput(List.of(workingDay(MONDAY)), null));
    }

    @Test
    void rejectsNullElements() {
        ValidationException days = assertThrows(ValidationException.class,
                () -> new EvaluationInput(Arrays.asList(workingDay(MONDAY), null), List.of()));
        ValidationException intervals = assertThrows(ValidationException.class,
                () -> new EvaluationInput(List.of(workingDay(MONDAY)), Arrays.asList((AttendanceInterval) null)));

        assertEquals("days[1] must not be null", days.getMessage());
        assertEquals("intervals[0] must not be null", intervals.getMessage());
    }

    @Test
    void isNotAffectedByLaterChangesToSourceLists() {
        List<DayInfo> days = new ArrayList<>(List.of(workingDay(MONDAY)));
        List<AttendanceInterval> intervals = new ArrayList<>(List.of(interval(MONDAY, 7, 11)));
        EvaluationInput input = new EvaluationInput(days, intervals);

        days.add(workingDay(TUESDAY));
        intervals.clear();

        assertEquals(1, input.days().size());
        assertEquals(1, input.intervals().size());
    }

    @Test
    void exposesUnmodifiableLists() {
        EvaluationInput input = new EvaluationInput(List.of(workingDay(MONDAY)), List.of());

        assertThrows(UnsupportedOperationException.class, () -> input.days().add(workingDay(TUESDAY)));
        assertThrows(UnsupportedOperationException.class, () -> input.intervals().add(interval(MONDAY, 7, 11)));
    }
}
