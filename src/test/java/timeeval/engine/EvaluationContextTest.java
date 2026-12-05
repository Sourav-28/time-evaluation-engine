package timeeval.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import timeeval.domain.AttendanceInterval;
import timeeval.domain.DayInfo;
import timeeval.domain.EvaluationInput;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.domain.TimeWindow;

class EvaluationContextTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final TimeWindow OFFICE_HOURS = new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0));
    private static final Period WEEK = Period.containing(PeriodType.WEEK, MONDAY);

    private static final AttendanceInterval MONDAY_MORNING = interval(MONDAY, 7, 11);
    private static final AttendanceInterval MONDAY_AFTERNOON = interval(MONDAY, 12, 16);
    private static final AttendanceInterval TUESDAY_MORNING = interval(MONDAY.plusDays(1), 8, 12);

    private final WageLedger ledger = new WageLedger();
    private final EvaluationContext context = new EvaluationContext(
            new EvaluationInput(
                    WEEK.dates().stream().map(EvaluationContextTest::standardDay).toList(),
                    List.of(MONDAY_MORNING, TUESDAY_MORNING, MONDAY_AFTERNOON)),
            ledger);

    /** Weekdays expect 8 hours within office hours; weekends expect nothing and have no window. */
    private static DayInfo standardDay(LocalDate date) {
        boolean weekend = date.getDayOfWeek().getValue() >= 6;
        return weekend
                ? new DayInfo(date, date.getDayOfWeek(), false, Duration.ZERO, null)
                : new DayInfo(date, date.getDayOfWeek(), false, Duration.ofHours(8), OFFICE_HOURS);
    }

    private static AttendanceInterval interval(LocalDate date, int startHour, int endHour) {
        return new AttendanceInterval(date, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
    }

    private static Period day(LocalDate date) {
        return Period.containing(PeriodType.DAY, date);
    }

    @Test
    void dayReturnsDayInformation() {
        assertEquals(standardDay(MONDAY), context.day(day(MONDAY)));
    }

    @Test
    void knownDayWithoutAttendanceHasNoIntervals() {
        assertTrue(context.intervals(day(MONDAY.plusDays(2))).isEmpty());
    }

    @Test
    void intervalsReturnsOnlyThatDayInInputOrder() {
        assertEquals(List.of(MONDAY_MORNING, MONDAY_AFTERNOON), context.intervals(day(MONDAY)));
    }

    @Test
    void missingDayInformationFails() {
        Period unknown = day(LocalDate.of(2026, 12, 21));

        assertThrows(IllegalStateException.class, () -> context.day(unknown));
        assertThrows(IllegalStateException.class, () -> context.intervals(unknown));
    }

    @Test
    void rejectsNonDayPeriods() {
        assertThrows(IllegalStateException.class, () -> context.day(WEEK));
        assertThrows(IllegalStateException.class, () -> context.intervals(WEEK));
    }

    @Test
    void expectedDurationSumsDaysOfPeriod() {
        assertEquals(Duration.ofHours(8), context.expectedDuration(day(MONDAY)));
        assertEquals(Duration.ofHours(40), context.expectedDuration(WEEK));
    }

    @Test
    void expectedDurationFailsWhenDayInformationIsMissing() {
        Period december = Period.containing(PeriodType.MONTH, MONDAY);

        assertThrows(IllegalStateException.class, () -> context.expectedDuration(december));
    }

    @Test
    void intervalsAreUnmodifiable() {
        assertThrows(UnsupportedOperationException.class,
                () -> context.intervals(day(MONDAY)).add(TUESDAY_MORNING));
    }

    @Test
    void lookupSeesResultsRecordedAfterCreation() {
        for (LocalDate date : WEEK.dates()) {
            ledger.record(new WageKey("WAGE_A", day(date)), Optional.of(Duration.ofHours(1)));
        }

        assertEquals(Optional.of(Duration.ofHours(1)), context.lookup("WAGE_A", day(MONDAY)));
        assertEquals(7, context.lookupDays("WAGE_A", WEEK).size());
    }
}
