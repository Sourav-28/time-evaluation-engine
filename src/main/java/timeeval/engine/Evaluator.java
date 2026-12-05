package timeeval.engine;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import timeeval.domain.DayInfo;
import timeeval.domain.EvaluationInput;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.domain.Wage;
import timeeval.rules.RuleSet;
import timeeval.rules.WageRule;

/**
 * Evaluates a rule set against an input. Rules run in configuration order; each rule is
 * evaluated for every complete period of its type before the next rule starts.
 */
public final class Evaluator {

    public EvaluationResult evaluate(EvaluationInput input, RuleSet rules) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(rules, "rules");

        Set<LocalDate> available = input.days().stream().map(DayInfo::date).collect(Collectors.toUnmodifiableSet());
        Map<PeriodType, List<Period>> complete = new EnumMap<>(PeriodType.class);
        List<Period> incomplete = new ArrayList<>();
        for (PeriodType type : configuredTypes(rules)) {
            Map<Boolean, List<Period>> split = Period.periodsTouching(type, available).stream()
                    .collect(Collectors.partitioningBy(period -> period.isCompleteFor(available)));
            complete.put(type, split.get(true));
            incomplete.addAll(split.get(false));
        }

        WageLedger ledger = new WageLedger();
        EvaluationContext context = new EvaluationContext(input, ledger);
        List<Wage> wages = new ArrayList<>();
        for (WageRule rule : rules.wages()) {
            for (Period period : complete.get(rule.period())) {
                Optional<Duration> outcome = applies(rule, period, context)
                        ? rule.calc().evaluate(period, context)
                        : Optional.empty();
                ledger.record(new WageKey(rule.name(), period), outcome);
                if (rule.emit()) {
                    outcome.ifPresent(amount -> wages.add(new Wage(rule.name(), period, amount)));
                }
            }
        }

        List<Period> completePeriods = complete.values().stream().flatMap(List::stream).toList();
        return new EvaluationResult(wages, completePeriods, incomplete);
    }

    private static Set<PeriodType> configuredTypes(RuleSet rules) {
        Set<PeriodType> types = EnumSet.noneOf(PeriodType.class);
        rules.wages().forEach(rule -> types.add(rule.period()));
        return types;
    }

    /** Conditions exist only on DAY rules; other rules always apply. */
    private static boolean applies(WageRule rule, Period period, EvaluationContext context) {
        return rule.period() != PeriodType.DAY || rule.appliesTo(context.day(period));
    }
}
