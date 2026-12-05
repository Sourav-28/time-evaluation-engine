package timeeval.engine;

import java.util.List;
import timeeval.domain.Period;
import timeeval.domain.Wage;

/**
 * Outcome of one evaluation: the emitted wages, the complete periods that were evaluated,
 * and the incomplete periods that were skipped, each in deterministic order.
 */
public record EvaluationResult(List<Wage> wages, List<Period> completePeriods, List<Period> incompletePeriods) {

    public EvaluationResult {
        wages = List.copyOf(wages);
        completePeriods = List.copyOf(completePeriods);
        incompletePeriods = List.copyOf(incompletePeriods);
    }
}
