package timeeval.engine;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.domain.Wage;

/**
 * Write-once store of wage results. Each recorded key holds either a calculated
 * amount or {@link Optional#empty()} when the rule was skipped for that period.
 */
public final class WageLedger {

    private final Map<WageKey, Optional<Duration>> results = new HashMap<>();

    /** Records the outcome for a key; each key can be recorded only once. */
    public void record(WageKey key, Optional<Duration> outcome) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(outcome, "outcome");
        outcome.ifPresent(Wage::requireValidAmount);
        if (results.putIfAbsent(key, outcome) != null) {
            throw new IllegalStateException("result already recorded for " + key);
        }
    }

    /** Returns the recorded outcome; empty means skipped. Fails if nothing was recorded. */
    public Optional<Duration> lookup(WageKey key) {
        Objects.requireNonNull(key, "key");
        Optional<Duration> outcome = results.get(key);
        if (outcome == null) {
            throw new IllegalStateException("no result recorded for " + key);
        }
        return outcome;
    }

    /** Returns the daily outcomes of the named wage for each date of the period, in chronological order. */
    public List<Optional<Duration>> lookupDays(String name, Period period) {
        Objects.requireNonNull(period, "period");
        return period.dates().stream()
                .map(date -> lookup(new WageKey(name, Period.containing(PeriodType.DAY, date))))
                .toList();
    }
}
