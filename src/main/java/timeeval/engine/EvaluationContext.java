package timeeval.engine;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import timeeval.domain.AttendanceInterval;
import timeeval.domain.DayInfo;
import timeeval.domain.EvaluationInput;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;

/**
 * Read-only view of the evaluation input and of wage results recorded so far,
 * as seen by calculation blocks.
 */
public final class EvaluationContext {

    private final Map<LocalDate, DayInfo> days;
    private final Map<LocalDate, List<AttendanceInterval>> intervals;
    private final WageLedger ledger;

    public EvaluationContext(EvaluationInput input, WageLedger ledger) {
        Objects.requireNonNull(input, "input");
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.days = input.days().stream()
                .collect(Collectors.toUnmodifiableMap(DayInfo::date, Function.identity()));
        this.intervals = Map.copyOf(input.intervals().stream()
                .collect(Collectors.groupingBy(AttendanceInterval::date, Collectors.toUnmodifiableList())));
    }

    /** Returns the day information of a DAY period. */
    public DayInfo day(Period day) {
        return dayInfo(dateOf(day));
    }

    /** Returns the attendance intervals of a DAY period; empty if the day has no attendance. */
    public List<AttendanceInterval> intervals(Period day) {
        LocalDate date = dateOf(day);
        dayInfo(date);
        return intervals.getOrDefault(date, List.of());
    }

    /** Returns the sum of expected working durations of all dates in the period. */
    public Duration expectedDuration(Period period) {
        return period.dates().stream()
                .map(date -> dayInfo(date).expectedDuration())
                .reduce(Duration.ZERO, Duration::plus);
    }

    /** Returns the recorded result of the named wage for the period; empty means skipped. */
    public Optional<Duration> lookup(String name, Period period) {
        return ledger.lookup(new WageKey(name, period));
    }

    /** Returns the daily results of the named wage for each date of the period, in chronological order. */
    public List<Optional<Duration>> lookupDays(String name, Period period) {
        return ledger.lookupDays(name, period);
    }

    private static LocalDate dateOf(Period day) {
        if (day.type() != PeriodType.DAY) {
            throw new IllegalStateException("a DAY period is required: " + day);
        }
        return day.start();
    }

    private DayInfo dayInfo(LocalDate date) {
        DayInfo info = days.get(date);
        if (info == null) {
            throw new IllegalStateException("no day information for " + date);
        }
        return info;
    }
}
