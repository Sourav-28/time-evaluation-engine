package timeeval.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static timeeval.engine.EvaluationFixtures.amount;
import static timeeval.engine.EvaluationFixtures.count;
import static timeeval.engine.EvaluationFixtures.evaluate;
import static timeeval.engine.EvaluationFixtures.freeDay;
import static timeeval.engine.EvaluationFixtures.hours;
import static timeeval.engine.EvaluationFixtures.input;
import static timeeval.engine.EvaluationFixtures.interval;
import static timeeval.engine.EvaluationFixtures.rules;
import static timeeval.engine.EvaluationFixtures.standardDays;
import static timeeval.engine.EvaluationFixtures.workday;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import timeeval.domain.EvaluationInput;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.domain.Wage;
import timeeval.io.Json;
import timeeval.rules.RuleSet;

/** Integration behaviour of the evaluator: periods, ordering, skipping, hiding and independence. */
class EvaluatorTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 15);
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 12, 16);
    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 18);
    private static final LocalDate SUNDAY = LocalDate.of(2026, 12, 20);

    private static final String ATTENDANCE = "{ \"name\": \"ATT\", \"period\": \"DAY\", \"calc\": { \"type\": \"attendance\" } }";
    private static final String HIDDEN_ATTENDANCE =
            "{ \"name\": \"ATT\", \"period\": \"DAY\", \"emit\": false, \"calc\": { \"type\": \"attendance\" } }";
    private static final String WEEKLY_ATTENDANCE =
            "{ \"name\": \"ATT_WEEK\", \"period\": \"WEEK\", \"calc\": { \"type\": \"sum\", \"of\": \"ATT\" } }";
    private static final String MONTHLY_ATTENDANCE =
            "{ \"name\": \"ATT_MONTH\", \"period\": \"MONTH\", \"calc\": { \"type\": \"sum\", \"of\": \"ATT\" } }";
    private static final String SUNDAY_ONLY = "{ \"name\": \"SUNDAY_ONLY\", \"period\": \"DAY\","
            + " \"when\": { \"weekdays\": [\"SUNDAY\"] }, \"calc\": { \"type\": \"ref\", \"of\": \"ATT\" } }";
    private static final String OVER_ONE_HOUR = "{ \"name\": \"OVER\", \"period\": \"DAY\","
            + " \"calc\": { \"type\": \"excess\", \"of\": \"ATT\", \"threshold\": \"PT1H\" } }";

    private static List<LocalDate> starts(EvaluationResult result, String name) {
        return result.wages().stream().filter(w -> w.name().equals(name)).map(w -> w.period().start()).toList();
    }

    @Test
    void aggregatesCompleteMonth() {
        LocalDate first = LocalDate.of(2027, 2, 1);
        LocalDate last = LocalDate.of(2027, 2, 28);
        List<String> intervals = first.datesUntil(last.plusDays(1))
                .filter(date -> date.getDayOfWeek().getValue() <= 5)
                .map(date -> interval(date, "08:00", "17:00"))
                .toList();
        String overtime = "{ \"name\": \"OVERTIME_MONTH\", \"period\": \"MONTH\","
                + " \"calc\": { \"type\": \"excess\", \"of\": \"ATT_MONTH\", \"threshold\": \"EXPECTED\" } }";

        EvaluationResult result = evaluate(
                rules(HIDDEN_ATTENDANCE, WEEKLY_ATTENDANCE, MONTHLY_ATTENDANCE, overtime),
                input(standardDays(first, last), intervals));

        assertEquals(List.of(first, first.plusWeeks(1), first.plusWeeks(2), first.plusWeeks(3)),
                starts(result, "ATT_WEEK"));
        assertTrue(starts(result, "ATT_WEEK").stream().allMatch(start -> amount(result, "ATT_WEEK", start).equals(hours(45))));
        assertEquals(hours(180), amount(result, "ATT_MONTH", first));
        assertEquals(hours(20), amount(result, "OVERTIME_MONTH", first));
        assertEquals(6, result.wages().size());
        assertTrue(result.incompletePeriods().isEmpty());
    }

    @Test
    void reportsIncompleteWeeksOnceAndEvaluatesOnlyCompletePeriods() {
        String weeklyCopy = "{ \"name\": \"ATT_WEEK_COPY\", \"period\": \"WEEK\","
                + " \"calc\": { \"type\": \"ref\", \"of\": \"ATT_WEEK\" } }";

        EvaluationResult result = evaluate(
                rules(ATTENDANCE, WEEKLY_ATTENDANCE, weeklyCopy, MONTHLY_ATTENDANCE),
                input(standardDays(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)), List.of()));

        assertEquals(List.of(
                Period.containing(PeriodType.WEEK, LocalDate.of(2026, 11, 30)),
                Period.containing(PeriodType.WEEK, LocalDate.of(2026, 12, 28))), result.incompletePeriods());
        List<LocalDate> completeWeeks = List.of(LocalDate.of(2026, 12, 7), MONDAY, LocalDate.of(2026, 12, 21));
        assertEquals(completeWeeks, starts(result, "ATT_WEEK"));
        assertEquals(completeWeeks, starts(result, "ATT_WEEK_COPY"));
        assertEquals(Optional.of(Duration.ZERO), amount(result, "ATT_MONTH", LocalDate.of(2026, 12, 1)));
    }

    @Test
    void reportsIncompleteMonth() {
        EvaluationResult result = evaluate(rules(ATTENDANCE, MONTHLY_ATTENDANCE),
                input(standardDays(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 20)), List.of()));

        assertEquals(List.of(Period.containing(PeriodType.MONTH, MONDAY)), result.incompletePeriods());
        assertEquals(0, count(result, "ATT_MONTH"));
        assertEquals(20, count(result, "ATT"));
    }

    @Test
    void evaluatesDailyRulesWhenOnlyPartialWeekIsKnown() {
        EvaluationResult result = evaluate(rules(ATTENDANCE, WEEKLY_ATTENDANCE),
                input(standardDays(WEDNESDAY, FRIDAY), List.of()));

        assertEquals(3, count(result, "ATT"));
        assertEquals(0, count(result, "ATT_WEEK"));
        assertEquals(List.of(Period.containing(PeriodType.WEEK, MONDAY)), result.incompletePeriods());
        assertEquals(3, result.completePeriods().size());
    }

    @Test
    void doesNotReportPeriodTypesThatAreNotConfigured() {
        EvaluationResult result = evaluate(rules(ATTENDANCE), input(standardDays(WEDNESDAY, FRIDAY), List.of()));

        assertTrue(result.incompletePeriods().isEmpty());
        assertEquals(3, result.wages().size());
    }

    @Test
    void emptyInputHasNoCompletePeriods() {
        EvaluationResult result = evaluate(rules(ATTENDANCE, WEEKLY_ATTENDANCE), input(List.of(), List.of()));

        assertTrue(result.completePeriods().isEmpty());
        assertTrue(result.incompletePeriods().isEmpty());
        assertTrue(result.wages().isEmpty());
    }

    @Test
    void distinguishesMissingDayInformationFromDayWithoutAttendance() {
        EvaluationResult result = evaluate(rules(ATTENDANCE),
                input(List.of(workday(MONDAY), workday(WEDNESDAY)), List.of(interval(MONDAY, "08:00", "12:00"))));

        assertEquals(hours(4), amount(result, "ATT", MONDAY));
        assertEquals(Optional.of(Duration.ZERO), amount(result, "ATT", WEDNESDAY));
        assertEquals(Optional.empty(), amount(result, "ATT", TUESDAY));
        assertEquals(2, result.wages().size());
    }

    @Test
    void skippedOutcomesPropagateToLaterRules() {
        String copy = "{ \"name\": \"COPY\", \"period\": \"DAY\", \"calc\": { \"type\": \"ref\", \"of\": \"SUNDAY_ONLY\" } }";

        EvaluationResult result = evaluate(rules(HIDDEN_ATTENDANCE, SUNDAY_ONLY, copy),
                input(List.of(workday(MONDAY), freeDay(SUNDAY, false)),
                        List.of(interval(MONDAY, "08:00", "12:00"), interval(SUNDAY, "10:00", "12:00"))));

        assertEquals(Optional.empty(), amount(result, "SUNDAY_ONLY", MONDAY));
        assertEquals(Optional.empty(), amount(result, "COPY", MONDAY));
        assertEquals(hours(2), amount(result, "SUNDAY_ONLY", SUNDAY));
        assertEquals(hours(2), amount(result, "COPY", SUNDAY));
    }

    @Test
    void hiddenResultsFeedLaterRules() {
        EvaluationResult result = evaluate(rules(HIDDEN_ATTENDANCE, OVER_ONE_HOUR),
                input(List.of(workday(MONDAY)), List.of(interval(MONDAY, "08:00", "12:00"))));

        assertEquals(Optional.empty(), amount(result, "ATT", MONDAY));
        assertEquals(hours(3), amount(result, "OVER", MONDAY));
    }

    @Test
    void allOutcomesHiddenOrSkippedIsStillASuccessfulEvaluation() {
        EvaluationResult result = evaluate(rules(HIDDEN_ATTENDANCE, SUNDAY_ONLY),
                input(List.of(workday(MONDAY)), List.of(interval(MONDAY, "08:00", "12:00"))));

        assertTrue(result.wages().isEmpty());
        assertEquals(List.of(Period.containing(PeriodType.DAY, MONDAY)), result.completePeriods());
    }

    @Test
    void ordersOutputByRuleThenPeriod() {
        EvaluationResult result = evaluate(rules(ATTENDANCE, OVER_ONE_HOUR),
                input(List.of(workday(TUESDAY), workday(MONDAY)),
                        List.of(interval(TUESDAY, "08:00", "10:00"), interval(MONDAY, "08:00", "11:00"))));

        assertEquals(List.of("ATT@" + MONDAY, "ATT@" + TUESDAY, "OVER@" + MONDAY, "OVER@" + TUESDAY),
                result.wages().stream().map(w -> w.name() + "@" + w.period().start()).toList());
    }

    @Test
    void repeatedEvaluationsAreIndependent() {
        Evaluator evaluator = new Evaluator();
        RuleSet rules = Json.parseRules(rules(ATTENDANCE, WEEKLY_ATTENDANCE));
        EvaluationInput week = Json.parseInput(input(standardDays(MONDAY, SUNDAY),
                List.of(interval(MONDAY, "08:00", "16:00"))));
        EvaluationInput otherWeek = Json.parseInput(input(standardDays(MONDAY, SUNDAY),
                List.of(interval(MONDAY, "08:00", "10:00"))));

        EvaluationResult first = evaluator.evaluate(week, rules);
        EvaluationResult second = evaluator.evaluate(week, rules);
        EvaluationResult other = evaluator.evaluate(otherWeek, rules);

        assertEquals(first, second);
        assertNotEquals(first, other);
        assertEquals(hours(2), amount(other, "ATT_WEEK", MONDAY));
    }

    @Test
    void resultListsAreUnmodifiable() {
        List<Wage> wages = new ArrayList<>();
        EvaluationResult result = new EvaluationResult(wages, List.of(), List.of());
        wages.add(new Wage("WAGE_A", Period.containing(PeriodType.DAY, MONDAY), Duration.ZERO));

        assertTrue(result.wages().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> result.completePeriods().add(null));
        assertThrows(UnsupportedOperationException.class, () -> result.incompletePeriods().add(null));
    }
}
