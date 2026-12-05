package timeeval.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static timeeval.engine.EvaluationFixtures.amount;
import static timeeval.engine.EvaluationFixtures.count;
import static timeeval.engine.EvaluationFixtures.evaluate;
import static timeeval.engine.EvaluationFixtures.hours;
import static timeeval.engine.EvaluationFixtures.input;
import static timeeval.engine.EvaluationFixtures.minutes;
import static timeeval.engine.EvaluationFixtures.standardDays;
import static timeeval.engine.EvaluationFixtures.workedWeek;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import timeeval.domain.Wage;

/** End-to-end evaluation of the five assignment scenarios from JSON configuration and input. */
class AssignmentScenarioTest {

    private static final Optional<Duration> ZERO = Optional.of(Duration.ZERO);
    private static final Optional<Duration> ABSENT = Optional.empty();

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 15);
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 12, 16);
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 17);
    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 18);
    private static final LocalDate SUNDAY = LocalDate.of(2026, 12, 20);
    private static final LocalDate CHRISTMAS = LocalDate.of(2026, 12, 25);
    private static final LocalDate EASTER_SUNDAY = LocalDate.of(2027, 3, 28);

    private static final String DAILY_RULES = """
            { "wages": [
              { "name": "ATTENDANCE", "period": "DAY", "calc": { "type": "attendance" } },
              { "name": "OVERTIME_DAILY", "period": "DAY",
                "calc": { "type": "excess", "of": "ATTENDANCE", "threshold": "EXPECTED" } },
              { "name": "OUTSIDE_WINDOW", "period": "DAY", "calc": { "type": "outsideWindow" } },
              { "name": "HOLIDAY_WORK", "period": "DAY", "when": { "publicHoliday": true },
                "calc": { "type": "ref", "of": "ATTENDANCE" } },
              { "name": "SUNDAY_WORK", "period": "DAY", "when": { "weekdays": ["SUNDAY"], "publicHoliday": false },
                "calc": { "type": "ref", "of": "ATTENDANCE" } }
            ] }
            """;

    private static final String DAILY_INPUT = """
            { "days": [
                { "date": "2026-12-14", "weekday": "MONDAY", "publicHoliday": false, "expectedDuration": "PT8H",
                  "expectedWindow": { "start": "08:00", "end": "17:00" } },
                { "date": "2026-12-15", "weekday": "TUESDAY", "publicHoliday": false, "expectedDuration": "PT8H",
                  "expectedWindow": { "start": "08:00", "end": "17:00" } },
                { "date": "2026-12-16", "weekday": "WEDNESDAY", "publicHoliday": false, "expectedDuration": "PT6H",
                  "expectedWindow": { "start": "08:00", "end": "14:00" } },
                { "date": "2026-12-17", "weekday": "THURSDAY", "publicHoliday": false, "expectedDuration": "PT8H",
                  "expectedWindow": { "start": "08:00", "end": "17:00" } },
                { "date": "2026-12-18", "weekday": "FRIDAY", "publicHoliday": false, "expectedDuration": "PT8H",
                  "expectedWindow": { "start": "08:00", "end": "17:00" } },
                { "date": "2026-12-20", "weekday": "SUNDAY", "publicHoliday": false, "expectedDuration": "PT0S" },
                { "date": "2026-12-25", "weekday": "FRIDAY", "publicHoliday": true, "expectedDuration": "PT0S" },
                { "date": "2027-03-28", "weekday": "SUNDAY", "publicHoliday": true, "expectedDuration": "PT0S" }
              ],
              "intervals": [
                { "date": "2026-12-14", "start": "07:00", "end": "11:00" },
                { "date": "2026-12-14", "start": "12:00", "end": "16:30" },
                { "date": "2026-12-15", "start": "07:47", "end": "12:00" },
                { "date": "2026-12-15", "start": "12:30", "end": "16:13" },
                { "date": "2026-12-16", "start": "08:00", "end": "15:00" },
                { "date": "2026-12-17", "start": "18:00", "end": "20:00" },
                { "date": "2026-12-20", "start": "10:00", "end": "14:00" },
                { "date": "2026-12-25", "start": "09:00", "end": "12:00" },
                { "date": "2027-03-28", "start": "09:00", "end": "13:00" }
              ] }
            """;

    private static final String RECONCILIATION_RULES = """
            { "wages": [
              { "name": "ATTENDANCE", "period": "DAY", "emit": false, "calc": { "type": "attendance" } },
              { "name": "OVERTIME_DAILY", "period": "DAY",
                "when": { "weekdays": ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"] },
                "calc": { "type": "excess", "of": "ATTENDANCE", "threshold": "PT8H" } },
              { "name": "ATTENDANCE_WEEK", "period": "WEEK", "emit": false,
                "calc": { "type": "sum", "of": "ATTENDANCE" } },
              { "name": "OVERTIME_DAILY_WEEK", "period": "WEEK", "emit": false,
                "calc": { "type": "sum", "of": "OVERTIME_DAILY" } },
              { "name": "OVERTIME_WEEKLY_GROSS", "period": "WEEK", "emit": false,
                "calc": { "type": "excess", "of": "ATTENDANCE_WEEK", "threshold": "PT40H" } },
              { "name": "OVERTIME_WEEKLY", "period": "WEEK",
                "calc": { "type": "subtract", "from": "OVERTIME_WEEKLY_GROSS", "minus": ["OVERTIME_DAILY_WEEK"] } }
            ] }
            """;

    private static final String DAILY_OVERTIME_ONLY_RULES = """
            { "wages": [
              { "name": "ATTENDANCE", "period": "DAY", "emit": false, "calc": { "type": "attendance" } },
              { "name": "OVERTIME_DAILY", "period": "DAY",
                "when": { "weekdays": ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"] },
                "calc": { "type": "excess", "of": "ATTENDANCE", "threshold": "PT8H" } }
            ] }
            """;

    private static final int[] EXAMPLE_A = {10, 10, 8, 8, 6, 0, 0};
    private static final int[] EXAMPLE_B = {9, 9, 8, 8, 8, 4, 0};

    private static String weekInput(int... dailyHours) {
        return input(standardDays(MONDAY, SUNDAY), workedWeek(MONDAY, dailyHours));
    }

    private static List<Wage> wagesNamed(EvaluationResult result, String name) {
        return result.wages().stream().filter(wage -> wage.name().equals(name)).toList();
    }

    // scenarios 1 to 4: daily wages

    @Test
    void dailyConfigurationEmitsExpectedNumberOfWages() {
        EvaluationResult result = evaluate(DAILY_RULES, DAILY_INPUT);

        assertEquals(8, count(result, "ATTENDANCE"));
        assertEquals(8, count(result, "OVERTIME_DAILY"));
        assertEquals(8, count(result, "OUTSIDE_WINDOW"));
        assertEquals(2, count(result, "HOLIDAY_WORK"));
        assertEquals(1, count(result, "SUNDAY_WORK"));
        assertEquals(27, result.wages().size());
        assertTrue(result.incompletePeriods().isEmpty());
    }

    @Test
    void scenario1AttendanceExcludesGaps() {
        EvaluationResult result = evaluate(DAILY_RULES, DAILY_INPUT);

        assertEquals(minutes(8 * 60 + 30), amount(result, "ATTENDANCE", MONDAY));
        assertEquals(minutes(7 * 60 + 56), amount(result, "ATTENDANCE", TUESDAY));
        assertEquals(ZERO, amount(result, "ATTENDANCE", FRIDAY));
    }

    @Test
    void scenario2DailyOvertimeAgainstExpectedDuration() {
        EvaluationResult result = evaluate(DAILY_RULES, DAILY_INPUT);

        assertEquals(minutes(30), amount(result, "OVERTIME_DAILY", MONDAY));
        assertEquals(ZERO, amount(result, "OVERTIME_DAILY", TUESDAY));
        assertEquals(hours(1), amount(result, "OVERTIME_DAILY", WEDNESDAY));
        assertEquals(ZERO, amount(result, "OVERTIME_DAILY", THURSDAY));
    }

    @Test
    void scenario3TimeOutsideExpectedWindow() {
        EvaluationResult result = evaluate(DAILY_RULES, DAILY_INPUT);

        assertEquals(hours(1), amount(result, "OUTSIDE_WINDOW", MONDAY));
        assertEquals(minutes(13), amount(result, "OUTSIDE_WINDOW", TUESDAY));
        assertEquals(hours(1), amount(result, "OUTSIDE_WINDOW", WEDNESDAY));
        assertEquals(hours(2), amount(result, "OUTSIDE_WINDOW", THURSDAY));
        assertEquals(hours(4), amount(result, "OUTSIDE_WINDOW", SUNDAY));
    }

    @Test
    void scenario4SundayAndPublicHolidayWork() {
        EvaluationResult result = evaluate(DAILY_RULES, DAILY_INPUT);

        assertEquals(hours(4), amount(result, "SUNDAY_WORK", SUNDAY));
        assertEquals(ABSENT, amount(result, "HOLIDAY_WORK", SUNDAY));

        assertEquals(hours(3), amount(result, "HOLIDAY_WORK", CHRISTMAS));
        assertEquals(ABSENT, amount(result, "SUNDAY_WORK", CHRISTMAS));

        assertEquals(hours(4), amount(result, "HOLIDAY_WORK", EASTER_SUNDAY));
        assertEquals(ABSENT, amount(result, "SUNDAY_WORK", EASTER_SUNDAY));
        assertEquals(hours(4), amount(result, "ATTENDANCE", EASTER_SUNDAY));
        assertEquals(hours(4), amount(result, "OVERTIME_DAILY", EASTER_SUNDAY));
        assertEquals(hours(4), amount(result, "OUTSIDE_WINDOW", EASTER_SUNDAY));
    }

    // scenario 5: weekly reconciliation

    @Test
    void scenario5ExampleA() {
        assertReconciliation(EXAMPLE_A, new long[] {2, 2, 0, 0, 0}, 42, 4, 2, 0);
    }

    @Test
    void scenario5ExampleB() {
        assertReconciliation(EXAMPLE_B, new long[] {1, 1, 0, 0, 0}, 46, 2, 6, 4);
    }

    @Test
    void weeklyReconciliationLeavesDailyOvertimeUnchanged() {
        for (int[] example : List.of(EXAMPLE_A, EXAMPLE_B)) {
            EvaluationResult reconciled = evaluate(RECONCILIATION_RULES, weekInput(example));
            EvaluationResult dailyOnly = evaluate(DAILY_OVERTIME_ONLY_RULES, weekInput(example));

            assertEquals(wagesNamed(dailyOnly, "OVERTIME_DAILY"), wagesNamed(reconciled, "OVERTIME_DAILY"));
        }
    }

    @Test
    void changingThresholdInConfigurationChangesResult() {
        EvaluationResult result = evaluate(RECONCILIATION_RULES.replace("\"PT8H\"", "\"PT7H\""), weekInput(EXAMPLE_A));

        assertEquals(hours(3), amount(result, "OVERTIME_DAILY", MONDAY));
        assertEquals(hours(1), amount(result, "OVERTIME_DAILY", WEDNESDAY));
        assertEquals(ZERO, amount(result, "OVERTIME_DAILY", FRIDAY));
        assertEquals(ZERO, amount(result, "OVERTIME_WEEKLY", MONDAY));
    }

    /**
     * Evaluates the reconciliation rules once as configured and once with all intermediate
     * rules emitted, and checks daily overtime, weekly intermediates and remaining weekly overtime.
     */
    private static void assertReconciliation(int[] dailyHours, long[] expectedDailyOvertime,
                                             long weeklyAttendance, long dailyOvertimeTotal,
                                             long grossWeeklyOvertime, long remainingWeeklyOvertime) {
        EvaluationResult result = evaluate(RECONCILIATION_RULES, weekInput(dailyHours));

        for (int i = 0; i < expectedDailyOvertime.length; i++) {
            assertEquals(hours(expectedDailyOvertime[i]), amount(result, "OVERTIME_DAILY", MONDAY.plusDays(i)));
        }
        assertEquals(ABSENT, amount(result, "OVERTIME_DAILY", MONDAY.plusDays(5)));
        assertEquals(ABSENT, amount(result, "OVERTIME_DAILY", SUNDAY));
        assertEquals(hours(remainingWeeklyOvertime), amount(result, "OVERTIME_WEEKLY", MONDAY));
        assertEquals(6, result.wages().size());

        EvaluationResult visible = evaluate(RECONCILIATION_RULES.replace("\"emit\": false", "\"emit\": true"),
                weekInput(dailyHours));

        assertEquals(hours(weeklyAttendance), amount(visible, "ATTENDANCE_WEEK", MONDAY));
        assertEquals(hours(dailyOvertimeTotal), amount(visible, "OVERTIME_DAILY_WEEK", MONDAY));
        assertEquals(hours(grossWeeklyOvertime), amount(visible, "OVERTIME_WEEKLY_GROSS", MONDAY));
        assertEquals(hours(remainingWeeklyOvertime), amount(visible, "OVERTIME_WEEKLY", MONDAY));
        assertEquals(7 + 5 + 4, visible.wages().size());
        assertEquals(wagesNamed(result, "OVERTIME_DAILY"), wagesNamed(visible, "OVERTIME_DAILY"));
    }
}
