package timeeval.calc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import timeeval.ValidationException;
import timeeval.domain.AttendanceInterval;
import timeeval.domain.DayInfo;
import timeeval.domain.EvaluationInput;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.domain.TimeWindow;
import timeeval.engine.EvaluationContext;
import timeeval.engine.WageKey;
import timeeval.engine.WageLedger;

class CalcBlocksTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final LocalDate SUNDAY = MONDAY.plusDays(6);
    private static final TimeWindow OFFICE_HOURS = new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0));
    private static final Period MONDAY_PERIOD = day(MONDAY);
    private static final Period WEEK = Period.containing(PeriodType.WEEK, MONDAY);
    private static final Threshold EIGHT_HOURS = new Threshold(Duration.ofHours(8));
    private static final Optional<Duration> SKIPPED = Optional.empty();

    private final WageLedger ledger = new WageLedger();

    /** Weekdays expect 8 hours within office hours; weekends expect nothing and have no window. */
    private static DayInfo standardDay(LocalDate date) {
        boolean weekend = date.getDayOfWeek().getValue() >= 6;
        return weekend
                ? new DayInfo(date, date.getDayOfWeek(), false, Duration.ZERO, null)
                : new DayInfo(date, date.getDayOfWeek(), false, Duration.ofHours(8), OFFICE_HOURS);
    }

    /** A context for the week of {@link #MONDAY} with the given attendance. */
    private EvaluationContext context(AttendanceInterval... intervals) {
        List<DayInfo> days = WEEK.dates().stream().map(CalcBlocksTest::standardDay).toList();
        return new EvaluationContext(new EvaluationInput(days, List.of(intervals)), ledger);
    }

    private static Period day(LocalDate date) {
        return Period.containing(PeriodType.DAY, date);
    }

    private static AttendanceInterval interval(LocalDate date, int startHour, int startMinute,
                                               int endHour, int endMinute) {
        return new AttendanceInterval(
                date, LocalTime.of(startHour, startMinute), LocalTime.of(endHour, endMinute));
    }

    private static Optional<Duration> hours(long hours) {
        return Optional.of(Duration.ofHours(hours));
    }

    private void record(String name, Period period, Optional<Duration> outcome) {
        ledger.record(new WageKey(name, period), outcome);
    }

    /** Records one daily value per date of the week, Monday first. */
    private void recordWeek(String name, long... dailyHours) {
        List<LocalDate> dates = WEEK.dates();
        for (int i = 0; i < dates.size(); i++) {
            record(name, day(dates.get(i)), hours(dailyHours[i]));
        }
    }

    // attendance

    @Test
    void attendanceSumsIntervalsExcludingGaps() {
        EvaluationContext context = context(interval(MONDAY, 7, 0, 11, 0), interval(MONDAY, 12, 0, 16, 30));

        assertEquals(Optional.of(Duration.ofMinutes(510)), new Attendance().evaluate(MONDAY_PERIOD, context));
    }

    @Test
    void attendanceWithoutIntervalsIsZero() {
        assertEquals(Optional.of(Duration.ZERO), new Attendance().evaluate(MONDAY_PERIOD, context()));
    }

    // outsideWindow

    @Test
    void outsideWindowCountsPartsBeforeAndAfterWindow() {
        EvaluationContext context = context(interval(MONDAY, 7, 0, 11, 0), interval(MONDAY, 12, 0, 18, 0));

        assertEquals(hours(2), new OutsideWindow().evaluate(MONDAY_PERIOD, context));
    }

    @Test
    void outsideWindowCountsIntervalEntirelyOutside() {
        EvaluationContext context = context(interval(MONDAY, 18, 0, 20, 0));

        assertEquals(hours(2), new OutsideWindow().evaluate(MONDAY_PERIOD, context));
    }

    @Test
    void outsideWindowIsZeroForIntervalEntirelyInside() {
        EvaluationContext context = context(interval(MONDAY, 9, 0, 12, 0));

        assertEquals(Optional.of(Duration.ZERO), new OutsideWindow().evaluate(MONDAY_PERIOD, context));
    }

    @Test
    void outsideWindowCountsAllAttendanceWithoutWindow() {
        EvaluationContext context = context(interval(SUNDAY, 9, 0, 13, 0));

        assertEquals(hours(4), new OutsideWindow().evaluate(day(SUNDAY), context));
    }

    @Test
    void outsideWindowWithoutIntervalsIsZero() {
        assertEquals(Optional.of(Duration.ZERO), new OutsideWindow().evaluate(MONDAY_PERIOD, context()));
    }

    @Test
    void dailyBlocksRejectNonDayPeriods() {
        EvaluationContext context = context();

        assertThrows(IllegalStateException.class, () -> new Attendance().evaluate(WEEK, context));
        assertThrows(IllegalStateException.class, () -> new OutsideWindow().evaluate(WEEK, context));
    }

    // ref

    @Test
    void refReturnsRecordedOutcomeUnchanged() {
        record("WAGE_A", MONDAY_PERIOD, hours(3));
        record("WAGE_B", MONDAY_PERIOD, Optional.of(Duration.ZERO));
        record("WAGE_C", MONDAY_PERIOD, SKIPPED);
        EvaluationContext context = context();

        assertEquals(hours(3), new Ref("WAGE_A").evaluate(MONDAY_PERIOD, context));
        assertEquals(Optional.of(Duration.ZERO), new Ref("WAGE_B").evaluate(MONDAY_PERIOD, context));
        assertEquals(SKIPPED, new Ref("WAGE_C").evaluate(MONDAY_PERIOD, context));
    }

    @Test
    void refFailsForMissingResult() {
        assertThrows(IllegalStateException.class, () -> new Ref("WAGE_A").evaluate(MONDAY_PERIOD, context()));
    }

    // sum

    @Test
    void sumAggregatesDaysIntoWeek() {
        recordWeek("WAGE_A", 10, 10, 8, 8, 6, 0, 0);

        assertEquals(hours(42), new Sum("WAGE_A").evaluate(WEEK, context()));
    }

    @Test
    void sumAggregatesDaysIntoMonth() {
        Period february = Period.containing(PeriodType.MONTH, LocalDate.of(2027, 2, 1));
        for (LocalDate date : february.dates()) {
            record("WAGE_A", day(date), hours(1));
        }

        assertEquals(hours(28), new Sum("WAGE_A").evaluate(february, context()));
    }

    @Test
    void sumIgnoresSkippedDays() {
        for (LocalDate date : WEEK.dates()) {
            boolean weekend = date.getDayOfWeek().getValue() >= 6;
            record("WAGE_A", day(date), weekend ? SKIPPED : hours(8));
        }

        assertEquals(hours(40), new Sum("WAGE_A").evaluate(WEEK, context()));
    }

    @Test
    void sumOfOnlySkippedDaysIsZero() {
        for (LocalDate date : WEEK.dates()) {
            record("WAGE_A", day(date), SKIPPED);
        }

        assertEquals(Optional.of(Duration.ZERO), new Sum("WAGE_A").evaluate(WEEK, context()));
    }

    @Test
    void sumFailsWhenADayIsMissing() {
        record("WAGE_A", MONDAY_PERIOD, hours(8));

        assertThrows(IllegalStateException.class, () -> new Sum("WAGE_A").evaluate(WEEK, context()));
    }

    @Test
    void sumRejectsDayPeriod() {
        record("WAGE_A", MONDAY_PERIOD, hours(8));

        assertThrows(IllegalStateException.class, () -> new Sum("WAGE_A").evaluate(MONDAY_PERIOD, context()));
    }

    // excess

    @Test
    void excessAboveFixedThreshold() {
        record("WAGE_A", MONDAY_PERIOD, hours(10));

        assertEquals(hours(2), new Excess("WAGE_A", EIGHT_HOURS).evaluate(MONDAY_PERIOD, context()));
    }

    @Test
    void excessAtOrBelowThresholdIsZero() {
        record("WAGE_A", MONDAY_PERIOD, hours(6));
        record("WAGE_B", MONDAY_PERIOD, hours(8));
        EvaluationContext context = context();

        assertEquals(Optional.of(Duration.ZERO), new Excess("WAGE_A", EIGHT_HOURS).evaluate(MONDAY_PERIOD, context));
        assertEquals(Optional.of(Duration.ZERO), new Excess("WAGE_B", EIGHT_HOURS).evaluate(MONDAY_PERIOD, context));
    }

    @Test
    void excessAboveExpectedDurationOfDay() {
        record("WAGE_A", MONDAY_PERIOD, Optional.of(Duration.ofMinutes(570)));

        assertEquals(Optional.of(Duration.ofMinutes(90)),
                new Excess("WAGE_A", Threshold.EXPECTED).evaluate(MONDAY_PERIOD, context()));
    }

    @Test
    void excessAboveExpectedDurationOfWeek() {
        record("WAGE_A", WEEK, hours(46));

        assertEquals(hours(6), new Excess("WAGE_A", Threshold.EXPECTED).evaluate(WEEK, context()));
    }

    @Test
    void excessPropagatesSkippedSource() {
        record("WAGE_A", MONDAY_PERIOD, SKIPPED);

        assertEquals(SKIPPED, new Excess("WAGE_A", EIGHT_HOURS).evaluate(MONDAY_PERIOD, context()));
    }

    @Test
    void excessFailsForMissingSource() {
        assertThrows(IllegalStateException.class,
                () -> new Excess("WAGE_A", EIGHT_HOURS).evaluate(MONDAY_PERIOD, context()));
    }

    // subtract

    @Test
    void subtractReconcilesAssignmentExamples() {
        record("GROSS_A", WEEK, hours(2));
        record("DEDUCTION_A", WEEK, hours(4));
        record("GROSS_B", WEEK, hours(6));
        record("DEDUCTION_B", WEEK, hours(2));
        EvaluationContext context = context();

        assertEquals(Optional.of(Duration.ZERO),
                new Subtract("GROSS_A", List.of("DEDUCTION_A")).evaluate(WEEK, context));
        assertEquals(hours(4), new Subtract("GROSS_B", List.of("DEDUCTION_B")).evaluate(WEEK, context));
    }

    @Test
    void subtractAppliesAllDeductions() {
        record("WAGE_A", WEEK, hours(10));
        record("WAGE_B", WEEK, hours(3));
        record("WAGE_C", WEEK, hours(2));

        assertEquals(hours(5), new Subtract("WAGE_A", List.of("WAGE_B", "WAGE_C")).evaluate(WEEK, context()));
    }

    @Test
    void subtractTreatsSkippedDeductionAsZero() {
        record("WAGE_A", WEEK, hours(5));
        record("WAGE_B", WEEK, SKIPPED);

        assertEquals(hours(5), new Subtract("WAGE_A", List.of("WAGE_B")).evaluate(WEEK, context()));
    }

    @Test
    void subtractPropagatesSkippedPrimary() {
        record("WAGE_A", WEEK, SKIPPED);
        record("WAGE_B", WEEK, hours(1));

        assertEquals(SKIPPED, new Subtract("WAGE_A", List.of("WAGE_B")).evaluate(WEEK, context()));
    }

    @Test
    void subtractFailsForMissingDeduction() {
        record("WAGE_A", WEEK, SKIPPED);

        assertThrows(IllegalStateException.class,
                () -> new Subtract("WAGE_A", List.of("WAGE_B")).evaluate(WEEK, context()));
    }

    @Test
    void subtractFailsForMissingPrimary() {
        record("WAGE_B", WEEK, hours(1));

        assertThrows(IllegalStateException.class,
                () -> new Subtract("WAGE_A", List.of("WAGE_B")).evaluate(WEEK, context()));
    }

    // construction

    @Test
    void constructorsRejectMissingOperandsAndCopyDeductions() {
        assertThrows(ValidationException.class, () -> new Ref(null));
        assertThrows(ValidationException.class, () -> new Sum(null));
        assertThrows(ValidationException.class, () -> new Excess(null, EIGHT_HOURS));
        assertThrows(ValidationException.class, () -> new Excess("WAGE_A", null));
        assertThrows(ValidationException.class, () -> new Subtract(null, List.of("WAGE_B")));
        assertThrows(ValidationException.class, () -> new Subtract("WAGE_A", null));
        assertThrows(ValidationException.class, () -> new Subtract("WAGE_A", List.of()));
        assertThrows(ValidationException.class, () -> new Subtract("WAGE_A", Arrays.asList("WAGE_B", null)));

        List<String> deductions = new ArrayList<>(List.of("WAGE_B"));
        Subtract subtract = new Subtract("WAGE_A", deductions);
        deductions.add("WAGE_C");

        assertEquals(List.of("WAGE_B"), subtract.minus());
    }

    @Test
    void constructorsRejectBlankReferences() {
        assertThrows(ValidationException.class, () -> new Ref(" "));
        assertThrows(ValidationException.class, () -> new Sum(""));
        assertThrows(ValidationException.class, () -> new Excess(" ", EIGHT_HOURS));
        assertThrows(ValidationException.class, () -> new Subtract(" ", List.of("WAGE_B")));
        ValidationException e = assertThrows(ValidationException.class,
                () -> new Subtract("WAGE_A", List.of("WAGE_B", " ")));

        assertEquals("minus[1] must not be blank", e.getMessage());
    }
}
