package timeeval.rules;

import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import timeeval.ValidationException;
import timeeval.domain.DayInfo;

class ConditionTest {

    private static final DayInfo REGULAR_MONDAY = unscheduled(LocalDate.of(2026, 12, 14), false);
    private static final DayInfo REGULAR_SATURDAY = unscheduled(LocalDate.of(2026, 12, 19), false);
    private static final DayInfo REGULAR_SUNDAY = unscheduled(LocalDate.of(2026, 12, 20), false);
    private static final DayInfo HOLIDAY_SUNDAY = unscheduled(LocalDate.of(2027, 3, 28), true);

    private static DayInfo unscheduled(LocalDate date, boolean publicHoliday) {
        return new DayInfo(date, date.getDayOfWeek(), publicHoliday, Duration.ZERO, null);
    }

    @Test
    void absentRestrictionsMatchEveryDay() {
        Condition any = new Condition(null, null);

        assertTrue(any.matches(REGULAR_MONDAY));
        assertTrue(any.matches(HOLIDAY_SUNDAY));
    }

    @Test
    void singleWeekdayMatchesOnlyThatWeekday() {
        Condition sunday = new Condition(List.of(SUNDAY), null);

        assertTrue(sunday.matches(REGULAR_SUNDAY));
        assertFalse(sunday.matches(REGULAR_MONDAY));
    }

    @Test
    void multipleWeekdaysAreAlternatives() {
        Condition weekend = new Condition(List.of(SATURDAY, SUNDAY), null);

        assertTrue(weekend.matches(REGULAR_SATURDAY));
        assertTrue(weekend.matches(REGULAR_SUNDAY));
        assertFalse(weekend.matches(REGULAR_MONDAY));
    }

    @Test
    void publicHolidayTrueAndFalseAreExplicitRestrictions() {
        Condition holiday = new Condition(null, true);
        Condition noHoliday = new Condition(null, false);

        assertTrue(holiday.matches(HOLIDAY_SUNDAY));
        assertFalse(holiday.matches(REGULAR_MONDAY));
        assertTrue(noHoliday.matches(REGULAR_MONDAY));
        assertFalse(noHoliday.matches(HOLIDAY_SUNDAY));
    }

    @Test
    void differentFieldsMustAllMatch() {
        Condition regularSunday = new Condition(List.of(SUNDAY), false);

        assertTrue(regularSunday.matches(REGULAR_SUNDAY));
        assertFalse(regularSunday.matches(HOLIDAY_SUNDAY));
        assertFalse(regularSunday.matches(REGULAR_MONDAY));
    }

    @Test
    void validatesAndCopiesWeekdays() {
        assertThrows(ValidationException.class, () -> new Condition(List.of(), null));
        assertThrows(ValidationException.class, () -> new Condition(Arrays.asList(MONDAY, null), null));

        List<DayOfWeek> weekdays = new ArrayList<>(List.of(SUNDAY));
        Condition condition = new Condition(weekdays, null);
        weekdays.add(MONDAY);

        assertEquals(List.of(SUNDAY), condition.weekdays());
    }
}
