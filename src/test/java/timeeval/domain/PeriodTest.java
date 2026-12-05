package timeeval.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static timeeval.domain.PeriodType.DAY;
import static timeeval.domain.PeriodType.MONTH;
import static timeeval.domain.PeriodType.WEEK;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PeriodTest {

    private static LocalDate date(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }

    /** All dates from {@code from} to {@code to}, both inclusive. */
    private static List<LocalDate> datesBetween(LocalDate from, LocalDate to) {
        return from.datesUntil(to.plusDays(1)).toList();
    }

    private static List<LocalDate> starts(List<Period> periods) {
        return periods.stream().map(Period::start).toList();
    }

    @Test
    void dayPeriodIsSingleDate() {
        Period day = Period.containing(DAY, date(2026, 12, 14));

        assertEquals(date(2026, 12, 14), day.start());
        assertEquals(date(2026, 12, 14), day.end());
        assertEquals(List.of(date(2026, 12, 14)), day.dates());
    }

    @Test
    void weekRunsFromMondayToSunday() {
        Period week = Period.containing(WEEK, date(2026, 12, 16));

        assertEquals(date(2026, 12, 14), week.start());
        assertEquals(date(2026, 12, 20), week.end());
    }

    @Test
    void mondayAndSundayBelongToSameWeek() {
        assertEquals(Period.containing(WEEK, date(2026, 12, 14)),
                Period.containing(WEEK, date(2026, 12, 20)));
    }

    @Test
    void sundayAndFollowingMondayBelongToDifferentWeeks() {
        assertNotEquals(Period.containing(WEEK, date(2026, 12, 20)),
                Period.containing(WEEK, date(2026, 12, 21)));
    }

    @Test
    void weekCrossingMonthBoundary() {
        Period week = Period.containing(WEEK, date(2026, 12, 1));

        assertEquals(date(2026, 11, 30), week.start());
        assertEquals(date(2026, 12, 6), week.end());
    }

    @Test
    void weekCrossingYearBoundary() {
        Period week = Period.containing(WEEK, date(2026, 12, 31));

        assertEquals(date(2026, 12, 28), week.start());
        assertEquals(date(2027, 1, 3), week.end());
        assertEquals(4, week.dates().stream().filter(d -> d.getYear() == 2026).count());
        assertEquals(3, week.dates().stream().filter(d -> d.getYear() == 2027).count());
    }

    @Test
    void monthRunsFromFirstToLastDay() {
        Period month = Period.containing(MONTH, date(2026, 12, 14));

        assertEquals(date(2026, 12, 1), month.start());
        assertEquals(date(2026, 12, 31), month.end());
        assertEquals(31, month.dates().size());
    }

    @Test
    void februaryInNonLeapYear() {
        Period february = Period.containing(MONTH, date(2027, 2, 10));

        assertEquals(date(2027, 2, 28), february.end());
        assertEquals(28, february.dates().size());
    }

    @Test
    void februaryInLeapYear() {
        Period february = Period.containing(MONTH, date(2028, 2, 10));

        assertEquals(date(2028, 2, 29), february.end());
        assertEquals(29, february.dates().size());
    }

    @Test
    void datesAreInclusiveAndChronological() {
        Period week = Period.containing(WEEK, date(2026, 12, 17));

        assertEquals(datesBetween(date(2026, 12, 14), date(2026, 12, 20)), week.dates());
    }

    @Test
    void rejectsBoundariesNotMatchingType() {
        assertThrows(IllegalArgumentException.class,
                () -> new Period(WEEK, date(2026, 12, 15), date(2026, 12, 21)));
        assertThrows(IllegalArgumentException.class,
                () -> new Period(DAY, date(2026, 12, 14), date(2026, 12, 15)));
    }

    @Test
    void weekIsCompleteWhenAllDatesAvailable() {
        Period week = Period.containing(WEEK, date(2026, 12, 14));

        assertTrue(week.isCompleteFor(Set.copyOf(datesBetween(date(2026, 12, 14), date(2026, 12, 20)))));
    }

    @Test
    void weekIsIncompleteWhenADateIsMissing() {
        Period week = Period.containing(WEEK, date(2026, 12, 14));
        Set<LocalDate> available = new HashSet<>(datesBetween(date(2026, 12, 14), date(2026, 12, 20)));
        available.remove(date(2026, 12, 16));

        assertFalse(week.isCompleteFor(available));
    }

    @Test
    void monthIsCompleteWhenAllDatesAvailable() {
        Period february = Period.containing(MONTH, date(2027, 2, 1));

        assertTrue(february.isCompleteFor(Set.copyOf(datesBetween(date(2027, 2, 1), date(2027, 2, 28)))));
    }

    @Test
    void monthIsIncompleteWhenADateIsMissing() {
        Period december = Period.containing(MONTH, date(2026, 12, 1));
        Set<LocalDate> available = new HashSet<>(datesBetween(date(2026, 12, 1), date(2026, 12, 31)));
        available.remove(date(2026, 12, 25));

        assertFalse(december.isCompleteFor(available));
    }

    @Test
    void periodsTouchingDecember2026() {
        List<LocalDate> december = datesBetween(date(2026, 12, 1), date(2026, 12, 31));
        Set<LocalDate> available = Set.copyOf(december);

        List<Period> weeks = Period.periodsTouching(WEEK, december);
        List<Period> completeWeeks = weeks.stream().filter(p -> p.isCompleteFor(available)).toList();
        List<Period> days = Period.periodsTouching(DAY, december);
        List<Period> months = Period.periodsTouching(MONTH, december);

        assertEquals(List.of(date(2026, 11, 30), date(2026, 12, 7), date(2026, 12, 14),
                date(2026, 12, 21), date(2026, 12, 28)), starts(weeks));
        assertEquals(List.of(date(2026, 12, 7), date(2026, 12, 14), date(2026, 12, 21)),
                starts(completeWeeks));
        assertEquals(december, starts(days));
        assertTrue(days.stream().allMatch(p -> p.isCompleteFor(available)));
        assertEquals(1, months.size());
        assertTrue(months.get(0).isCompleteFor(available));
    }

    @Test
    void periodsTouchingFebruary2027() {
        List<LocalDate> february = datesBetween(date(2027, 2, 1), date(2027, 2, 28));
        Set<LocalDate> available = Set.copyOf(february);

        List<Period> weeks = Period.periodsTouching(WEEK, february);
        List<Period> months = Period.periodsTouching(MONTH, february);

        assertEquals(4, weeks.size());
        assertTrue(weeks.stream().allMatch(p -> p.isCompleteFor(available)));
        assertEquals(1, months.size());
        assertTrue(months.get(0).isCompleteFor(available));
    }

    @Test
    void periodsTouchingSortsUnorderedDates() {
        List<Period> weeks = Period.periodsTouching(WEEK,
                List.of(date(2026, 12, 20), date(2026, 12, 1), date(2026, 12, 14)));

        assertEquals(List.of(date(2026, 11, 30), date(2026, 12, 14)), starts(weeks));
    }

    @Test
    void periodsTouchingEliminatesDuplicates() {
        List<Period> weeks = Period.periodsTouching(WEEK,
                List.of(date(2026, 12, 14), date(2026, 12, 15), date(2026, 12, 14)));

        assertEquals(List.of(Period.containing(WEEK, date(2026, 12, 14))), weeks);
    }

    @Test
    void periodsTouchingEmptyInput() {
        assertTrue(Period.periodsTouching(WEEK, List.of()).isEmpty());
    }

    @Test
    void dayInfoWithoutAttendanceCountsAsAvailable() {
        TimeWindow officeHours = new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0));
        List<DayInfo> days = datesBetween(date(2026, 12, 14), date(2026, 12, 20)).stream()
                .map(d -> new DayInfo(d, d.getDayOfWeek(), false, Duration.ofHours(8), officeHours))
                .toList();
        EvaluationInput input = new EvaluationInput(days, List.of());

        Set<LocalDate> available = input.days().stream().map(DayInfo::date).collect(Collectors.toSet());

        assertTrue(Period.containing(WEEK, date(2026, 12, 14)).isCompleteFor(available));
    }
}
