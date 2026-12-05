package timeeval.rules;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static timeeval.domain.PeriodType.DAY;
import static timeeval.domain.PeriodType.MONTH;
import static timeeval.domain.PeriodType.WEEK;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import timeeval.ValidationException;
import timeeval.calc.Attendance;
import timeeval.calc.Calc;
import timeeval.calc.Excess;
import timeeval.calc.OutsideWindow;
import timeeval.calc.Ref;
import timeeval.calc.Subtract;
import timeeval.calc.Sum;
import timeeval.calc.Threshold;
import timeeval.domain.PeriodType;

class RuleSetTest {

    private static final WageRule DAILY = rule("DAILY", DAY, new Attendance());
    private static final WageRule WEEKLY = rule("WEEKLY", WEEK, new Sum("DAILY"));
    private static final WageRule MONTHLY = rule("MONTHLY", MONTH, new Sum("DAILY"));

    private static WageRule rule(String name, PeriodType period, Calc calc) {
        return new WageRule(name, period, null, null, calc);
    }

    private static String errorsOf(WageRule... rules) {
        return assertThrows(ValidationException.class, () -> new RuleSet(List.of(rules))).getMessage();
    }

    @Test
    void preservesRuleOrderAndCopiesList() {
        List<WageRule> rules = new ArrayList<>(List.of(DAILY, WEEKLY, MONTHLY));
        RuleSet ruleSet = new RuleSet(rules);
        rules.clear();

        assertEquals(List.of(DAILY, WEEKLY, MONTHLY), ruleSet.wages());
    }

    @Test
    void rejectsMissingOrEmptyRuleList() {
        assertThrows(ValidationException.class, () -> new RuleSet(null));
        assertThrows(ValidationException.class, () -> new RuleSet(List.of()));
    }

    @Test
    void rejectsDuplicateNames() {
        assertTrue(errorsOf(DAILY, rule("DAILY", DAY, new OutsideWindow())).contains("duplicate wage name DAILY"));
    }

    @Test
    void rejectsUnknownReference() {
        assertTrue(errorsOf(rule("WAGE_A", DAY, new Ref("MISSING"))).contains("refers to unknown wage MISSING"));
    }

    @Test
    void rejectsForwardReference() {
        String errors = errorsOf(rule("WAGE_A", DAY, new Ref("DAILY")), DAILY);

        assertTrue(errors.contains("refers to DAILY, which is defined later"), errors);
    }

    @Test
    void rejectsSelfReference() {
        assertTrue(errorsOf(rule("WAGE_A", DAY, new Ref("WAGE_A"))).contains("wage WAGE_A: refers to itself"));
    }

    @Test
    void allowsReferencesToHiddenRules() {
        WageRule hidden = new WageRule("HIDDEN", DAY, null, false, new Attendance());

        assertDoesNotThrow(() -> new RuleSet(List.of(hidden, rule("VISIBLE", DAY, new Ref("HIDDEN")))));
    }

    @Test
    void rejectsDeductionWithDifferentPeriod() {
        String errors = errorsOf(DAILY, WEEKLY,
                rule("NET", WEEK, new Subtract("WEEKLY", List.of("DAILY"))));

        assertTrue(errors.contains("wage NET: refers to DAILY with period DAY, but WEEK is required"), errors);
    }

    @Test
    void reportsAllErrorsTogether() {
        String errors = errorsOf(
                rule("WAGE_A", WEEK, new Attendance()),
                rule("WAGE_B", DAY, new Ref("MISSING")),
                rule("WAGE_B", DAY, new Attendance()));

        assertTrue(errors.contains("Attendance calculation is not supported for WEEK rules"), errors);
        assertTrue(errors.contains("refers to unknown wage MISSING"), errors);
        assertTrue(errors.contains("duplicate wage name WAGE_B"), errors);
    }

    @ParameterizedTest(name = "{0} {1} rule using {2} source -> valid: {3}")
    @CsvSource({
            "attendance,    DAY,   ,      true",
            "attendance,    WEEK,  ,      false",
            "attendance,    MONTH, ,      false",
            "outsideWindow, DAY,   ,      true",
            "outsideWindow, WEEK,  ,      false",
            "outsideWindow, MONTH, ,      false",
            "ref,           DAY,   DAY,   true",
            "ref,           WEEK,  WEEK,  true",
            "ref,           MONTH, MONTH, true",
            "ref,           WEEK,  DAY,   false",
            "ref,           DAY,   WEEK,  false",
            "excess,        DAY,   DAY,   true",
            "excess,        MONTH, MONTH, true",
            "excess,        WEEK,  DAY,   false",
            "subtract,      WEEK,  WEEK,  true",
            "subtract,      MONTH, MONTH, true",
            "subtract,      WEEK,  DAY,   false",
            "sum,           WEEK,  DAY,   true",
            "sum,           MONTH, DAY,   true",
            "sum,           DAY,   DAY,   false",
            "sum,           MONTH, WEEK,  false",
            "sum,           WEEK,  WEEK,  false"
    })
    void enforcesPeriodCompatibility(String block, PeriodType rulePeriod, PeriodType sourcePeriod, boolean valid) {
        String source = sourcePeriod == null ? null : switch (sourcePeriod) {
            case DAY -> "DAILY";
            case WEEK -> "WEEKLY";
            case MONTH -> "MONTHLY";
        };
        Calc calc = switch (block) {
            case "attendance" -> new Attendance();
            case "outsideWindow" -> new OutsideWindow();
            case "ref" -> new Ref(source);
            case "excess" -> new Excess(source, Threshold.EXPECTED);
            case "subtract" -> new Subtract(source, List.of(source));
            case "sum" -> new Sum(source);
            default -> throw new IllegalArgumentException(block);
        };
        List<WageRule> rules = List.of(DAILY, WEEKLY, MONTHLY, rule("TARGET", rulePeriod, calc));

        if (valid) {
            assertDoesNotThrow(() -> new RuleSet(rules));
        } else {
            String errors = assertThrows(ValidationException.class, () -> new RuleSet(rules)).getMessage();
            assertTrue(errors.contains("wage TARGET:"), errors);
        }
    }
}
