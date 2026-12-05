package timeeval.calc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import timeeval.ValidationException;
import timeeval.domain.DayInfo;
import timeeval.domain.EvaluationInput;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.domain.TimeWindow;
import timeeval.engine.EvaluationContext;
import timeeval.engine.WageLedger;

class ThresholdTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final TimeWindow OFFICE_HOURS = new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0));
    private static final Period WEEK = Period.containing(PeriodType.WEEK, MONDAY);
    private static final Period FEBRUARY_2027 = Period.containing(PeriodType.MONTH, LocalDate.of(2027, 2, 1));

    /** Weekdays expect 8 hours within office hours; weekends expect nothing and have no window. */
    private static DayInfo standardDay(LocalDate date) {
        boolean weekend = date.getDayOfWeek().getValue() >= 6;
        return weekend
                ? new DayInfo(date, date.getDayOfWeek(), false, Duration.ZERO, null)
                : new DayInfo(date, date.getDayOfWeek(), false, Duration.ofHours(8), OFFICE_HOURS);
    }

    private static EvaluationContext contextFor(Period period) {
        List<DayInfo> days = period.dates().stream().map(ThresholdTest::standardDay).toList();
        return new EvaluationContext(new EvaluationInput(days, List.of()), new WageLedger());
    }

    @Test
    void parsesExpectedKeyword() {
        assertTrue(Threshold.parse("EXPECTED").isExpected());
    }

    @Test
    void parsesFixedIsoDurations() {
        Threshold eightHours = Threshold.parse("PT8H");

        assertFalse(eightHours.isExpected());
        assertEquals(Duration.ofHours(8), eightHours.fixed());
        assertEquals(Duration.ofHours(7).plusMinutes(30), Threshold.parse("PT7H30M").fixed());
    }

    @Test
    void rejectsNegativeDuration() {
        assertThrows(ValidationException.class, () -> Threshold.parse("-PT1H"));
    }

    @Test
    void rejectsFractionalMinutes() {
        assertThrows(ValidationException.class, () -> Threshold.parse("PT8H30S"));
        assertThrows(ValidationException.class, () -> Threshold.parse("PT8H0.5S"));
    }

    @Test
    void rejectsUnknownFormats() {
        assertThrows(ValidationException.class, () -> Threshold.parse("8 hours"));
        assertThrows(ValidationException.class, () -> Threshold.parse("expected"));
    }

    @Test
    void rejectsMissingValue() {
        assertThrows(ValidationException.class, () -> Threshold.parse(null));
    }

    @Test
    void fixedThresholdIgnoresPeriod() {
        Threshold eightHours = Threshold.parse("PT8H");
        EvaluationContext context = contextFor(WEEK);

        assertEquals(Duration.ofHours(8), eightHours.resolve(Period.containing(PeriodType.DAY, MONDAY), context));
        assertEquals(Duration.ofHours(8), eightHours.resolve(WEEK, context));
    }

    @Test
    void expectedThresholdResolvesForDayAndWeek() {
        EvaluationContext context = contextFor(WEEK);

        assertEquals(Duration.ofHours(8),
                Threshold.EXPECTED.resolve(Period.containing(PeriodType.DAY, MONDAY), context));
        assertEquals(Duration.ofHours(40), Threshold.EXPECTED.resolve(WEEK, context));
    }

    @Test
    void expectedThresholdResolvesForCompleteMonth() {
        // February 2027 has 20 weekdays of 8 expected hours each.
        assertEquals(Duration.ofHours(160),
                Threshold.EXPECTED.resolve(FEBRUARY_2027, contextFor(FEBRUARY_2027)));
    }
}
