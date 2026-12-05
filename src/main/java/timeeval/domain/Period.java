package timeeval.domain;

import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.temporal.TemporalAdjusters.firstDayOfMonth;
import static java.time.temporal.TemporalAdjusters.lastDayOfMonth;
import static java.time.temporal.TemporalAdjusters.nextOrSame;
import static java.time.temporal.TemporalAdjusters.previousOrSame;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A calendar day, week (Monday to Sunday) or month. Both boundaries are inclusive.
 */
public record Period(PeriodType type, LocalDate start, LocalDate end) {

    public Period {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!start.equals(startOf(type, start)) || !end.equals(endOf(type, start))) {
            throw new IllegalArgumentException(
                    "not a calendar " + type + ": " + start + " to " + end);
        }
    }

    /** Returns the period of the given type that contains the date. */
    public static Period containing(PeriodType type, LocalDate date) {
        return new Period(type, startOf(type, date), endOf(type, date));
    }

    /**
     * Returns every period of the given type that contains at least one of the dates,
     * in chronological order and without duplicates.
     */
    public static List<Period> periodsTouching(PeriodType type, Collection<LocalDate> dates) {
        return dates.stream()
                .map(date -> containing(type, date))
                .distinct()
                .sorted(Comparator.comparing(Period::start))
                .toList();
    }

    /** Returns all dates of this period in chronological order. */
    public List<LocalDate> dates() {
        return start.datesUntil(end.plusDays(1)).toList();
    }

    /** Returns whether every date of this period is among the available dates. */
    public boolean isCompleteFor(Set<LocalDate> availableDates) {
        return availableDates.containsAll(dates());
    }

    private static LocalDate startOf(PeriodType type, LocalDate date) {
        return switch (type) {
            case DAY -> date;
            case WEEK -> date.with(previousOrSame(MONDAY));
            case MONTH -> date.with(firstDayOfMonth());
        };
    }

    private static LocalDate endOf(PeriodType type, LocalDate date) {
        return switch (type) {
            case DAY -> date;
            case WEEK -> date.with(nextOrSame(SUNDAY));
            case MONTH -> date.with(lastDayOfMonth());
        };
    }
}
