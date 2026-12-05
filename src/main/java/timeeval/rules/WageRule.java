package timeeval.rules;

import timeeval.Require;
import timeeval.ValidationException;
import timeeval.calc.Calc;
import timeeval.domain.DayInfo;
import timeeval.domain.PeriodType;

/**
 * One configured wage: its name, evaluation period, optional day condition,
 * whether it appears in the output and its calculation.
 * An omitted or null {@code emit} means true.
 */
public record WageRule(String name, PeriodType period, Condition when, Boolean emit, Calc calc) {

    public WageRule {
        Require.nonBlank(name, "name");
        Require.present(period, "period");
        Require.present(calc, "calc");
        emit = emit == null ? Boolean.TRUE : emit;
        if (when != null && period != PeriodType.DAY) {
            throw new ValidationException("wage " + name + ": 'when' is only supported for DAY rules");
        }
    }

    /** Returns whether the rule applies to the day; a rule without a condition applies to every day. */
    public boolean appliesTo(DayInfo day) {
        return when == null || when.matches(day);
    }
}
