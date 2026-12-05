package timeeval.rules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import timeeval.Require;
import timeeval.ValidationException;
import timeeval.domain.PeriodType;

/**
 * The complete, validated rule configuration in evaluation order.
 * A rule may only refer to rules defined before it, with the period its calculation requires.
 */
public record RuleSet(List<WageRule> wages) {

    public RuleSet {
        wages = Require.presentElements(wages, "wages");
        if (wages.isEmpty()) {
            throw new ValidationException("wages must not be empty");
        }
        List<String> errors = validate(wages);
        if (!errors.isEmpty()) {
            throw new ValidationException("invalid rule configuration:\n  " + String.join("\n  ", errors));
        }
    }

    private static List<String> validate(List<WageRule> wages) {
        Set<String> allNames = wages.stream().map(WageRule::name).collect(Collectors.toSet());
        Map<String, PeriodType> earlier = new HashMap<>();
        List<String> errors = new ArrayList<>();
        for (WageRule rule : wages) {
            String prefix = "wage " + rule.name() + ": ";
            if (!rule.calc().supports(rule.period())) {
                errors.add(prefix + rule.calc().getClass().getSimpleName()
                        + " calculation is not supported for " + rule.period() + " rules");
            }
            PeriodType required = rule.calc().referencePeriod(rule.period());
            for (String reference : rule.calc().references()) {
                if (reference.equals(rule.name())) {
                    errors.add(prefix + "refers to itself");
                } else if (earlier.containsKey(reference)) {
                    if (earlier.get(reference) != required) {
                        errors.add(prefix + "refers to " + reference + " with period "
                                + earlier.get(reference) + ", but " + required + " is required");
                    }
                } else if (allNames.contains(reference)) {
                    errors.add(prefix + "refers to " + reference
                            + ", which is defined later; rules may only refer to earlier rules");
                } else {
                    errors.add(prefix + "refers to unknown wage " + reference);
                }
            }
            if (earlier.putIfAbsent(rule.name(), rule.period()) != null) {
                errors.add("duplicate wage name " + rule.name());
            }
        }
        return errors;
    }
}
