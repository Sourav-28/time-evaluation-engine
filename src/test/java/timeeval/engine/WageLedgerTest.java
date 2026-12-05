package timeeval.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;

class WageLedgerTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final Period WEEK = Period.containing(PeriodType.WEEK, MONDAY);

    private final WageLedger ledger = new WageLedger();

    private static WageKey dayKey(String name, LocalDate date) {
        return new WageKey(name, Period.containing(PeriodType.DAY, date));
    }

    private static Optional<Duration> hours(long hours) {
        return Optional.of(Duration.ofHours(hours));
    }

    /** Records hours equal to the day of month for every date of the period. */
    private void recordEveryDay(String name, Period period) {
        for (LocalDate date : period.dates()) {
            ledger.record(dayKey(name, date), hours(date.getDayOfMonth()));
        }
    }

    @Test
    void storesAndRetrievesPositiveDuration() {
        ledger.record(dayKey("WAGE_A", MONDAY), hours(2));

        assertEquals(hours(2), ledger.lookup(dayKey("WAGE_A", MONDAY)));
    }

    @Test
    void storesAndRetrievesZeroDuration() {
        ledger.record(dayKey("WAGE_A", MONDAY), Optional.of(Duration.ZERO));

        Optional<Duration> result = ledger.lookup(dayKey("WAGE_A", MONDAY));

        assertTrue(result.isPresent());
        assertEquals(Duration.ZERO, result.get());
    }

    @Test
    void storesSkippedResultDistinctFromZero() {
        ledger.record(dayKey("WAGE_A", MONDAY), Optional.empty());
        ledger.record(dayKey("WAGE_B", MONDAY), Optional.of(Duration.ZERO));

        assertEquals(Optional.empty(), ledger.lookup(dayKey("WAGE_A", MONDAY)));
        assertNotEquals(ledger.lookup(dayKey("WAGE_A", MONDAY)), ledger.lookup(dayKey("WAGE_B", MONDAY)));
    }

    @Test
    void lookupOfMissingEntryFails() {
        assertThrows(IllegalStateException.class, () -> ledger.lookup(dayKey("WAGE_A", MONDAY)));
    }

    @Test
    void rejectsDuplicateWritesAndKeepsOriginal() {
        WageKey valued = dayKey("WAGE_A", MONDAY);
        WageKey skipped = dayKey("WAGE_B", MONDAY);
        ledger.record(valued, hours(2));
        ledger.record(skipped, Optional.empty());

        assertThrows(IllegalStateException.class, () -> ledger.record(valued, hours(3)));
        assertThrows(IllegalStateException.class, () -> ledger.record(valued, Optional.empty()));
        assertThrows(IllegalStateException.class, () -> ledger.record(skipped, hours(3)));
        assertThrows(IllegalStateException.class, () -> ledger.record(skipped, Optional.empty()));

        assertEquals(hours(2), ledger.lookup(valued));
        assertEquals(Optional.empty(), ledger.lookup(skipped));
    }

    @Test
    void rejectsNullKeyOrOutcome() {
        assertThrows(NullPointerException.class, () -> ledger.record(null, hours(1)));
        assertThrows(NullPointerException.class, () -> ledger.record(dayKey("WAGE_A", MONDAY), null));
    }

    @Test
    void rejectsInvalidDurationsWithoutStoringThem() {
        WageKey key = dayKey("WAGE_A", MONDAY);

        assertThrows(IllegalArgumentException.class,
                () -> ledger.record(key, Optional.of(Duration.ofHours(-1))));
        assertThrows(IllegalArgumentException.class,
                () -> ledger.record(key, Optional.of(Duration.ofHours(1).plusSeconds(30))));
        assertThrows(IllegalArgumentException.class,
                () -> ledger.record(key, Optional.of(Duration.ofHours(1).plusNanos(1))));
        assertThrows(IllegalStateException.class, () -> ledger.lookup(key));
    }

    @Test
    void lookupDaysReturnsChronologicalOrderRegardlessOfRecordingOrder() {
        List<LocalDate> shuffled = new ArrayList<>(WEEK.dates());
        Collections.reverse(shuffled);
        shuffled.add(0, shuffled.remove(3));
        for (LocalDate date : shuffled) {
            ledger.record(dayKey("WAGE_A", date), hours(date.getDayOfMonth()));
        }

        assertEquals(List.of(hours(14), hours(15), hours(16), hours(17), hours(18), hours(19), hours(20)),
                ledger.lookupDays("WAGE_A", WEEK));
    }

    @Test
    void lookupDaysPreservesSkippedDays() {
        for (LocalDate date : WEEK.dates()) {
            boolean weekend = date.getDayOfWeek().getValue() >= 6;
            ledger.record(dayKey("WAGE_A", date), weekend ? Optional.empty() : hours(8));
        }

        List<Optional<Duration>> days = ledger.lookupDays("WAGE_A", WEEK);

        assertEquals(7, days.size());
        assertEquals(hours(8), days.get(4));
        assertEquals(Optional.empty(), days.get(5));
        assertEquals(Optional.empty(), days.get(6));
    }

    @Test
    void lookupDaysAcrossYearAndMonthBoundaries() {
        Period yearEndWeek = Period.containing(PeriodType.WEEK, LocalDate.of(2026, 12, 31));
        Period february = Period.containing(PeriodType.MONTH, LocalDate.of(2027, 2, 1));
        recordEveryDay("WAGE_A", yearEndWeek);
        recordEveryDay("WAGE_A", february);

        assertEquals(List.of(hours(28), hours(29), hours(30), hours(31), hours(1), hours(2), hours(3)),
                ledger.lookupDays("WAGE_A", yearEndWeek));
        List<Optional<Duration>> februaryDays = ledger.lookupDays("WAGE_A", february);
        assertEquals(28, februaryDays.size());
        assertEquals(hours(1), februaryDays.get(0));
        assertEquals(hours(28), februaryDays.get(27));
    }

    @Test
    void lookupDaysFailsWhenADayIsMissing() {
        for (LocalDate date : WEEK.dates()) {
            if (!date.equals(MONDAY.plusDays(2))) {
                ledger.record(dayKey("WAGE_A", date), hours(8));
            }
        }

        assertThrows(IllegalStateException.class, () -> ledger.lookupDays("WAGE_A", WEEK));
    }

    @Test
    void lookupDaysReturnsOnlyTheNamedWage() {
        for (LocalDate date : WEEK.dates()) {
            ledger.record(dayKey("WAGE_A", date), hours(8));
            ledger.record(dayKey("WAGE_B", date), hours(1));
        }

        assertTrue(ledger.lookupDays("WAGE_A", WEEK).stream().allMatch(hours(8)::equals));
    }
}
