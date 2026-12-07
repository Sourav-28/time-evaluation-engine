package timeeval.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.exc.InvalidDefinitionException;
import com.fasterxml.jackson.databind.exc.ValueInstantiationException;
import com.fasterxml.jackson.databind.type.TypeFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import timeeval.ValidationException;
import timeeval.calc.Attendance;
import timeeval.calc.Excess;
import timeeval.calc.OutsideWindow;
import timeeval.calc.Ref;
import timeeval.calc.Subtract;
import timeeval.calc.Sum;
import timeeval.calc.Threshold;
import timeeval.domain.AttendanceInterval;
import timeeval.domain.DayInfo;
import timeeval.domain.EvaluationInput;
import timeeval.domain.PeriodType;
import timeeval.domain.TimeWindow;
import timeeval.rules.RuleSet;
import timeeval.rules.WageRule;

class JsonTest {

    private static final String INPUT = """
            {
              "days": [
                { "date": "2026-12-14", "weekday": "MONDAY", "publicHoliday": false,
                  "expectedDuration": "PT7H30M", "expectedWindow": { "start": "08:00", "end": "17:00" } },
                { "date": "2027-03-28", "weekday": "SUNDAY", "publicHoliday": true, "expectedDuration": "PT0S" }
              ],
              "intervals": [
                { "date": "2026-12-14", "start": "07:47", "end": "16:13" }
              ]
            }
            """;

    private static final String DAY_FIELDS =
            "\"date\": \"2026-12-14\", \"weekday\": \"MONDAY\", \"publicHoliday\": false, \"expectedDuration\": \"PT0S\"";

    private static final String ATTENDANCE_RULE =
            "{ \"name\": \"WAGE_A\", \"period\": \"DAY\", \"calc\": { \"type\": \"attendance\" } }";

    private static String inputWithDay(String dayFields) {
        return "{ \"days\": [ { " + dayFields + " } ], \"intervals\": [] }";
    }

    private static String rulesWith(String... rules) {
        return "{ \"wages\": [ " + String.join(", ", rules) + " ] }";
    }

    private static String inputError(String json) {
        return assertThrows(ValidationException.class, () -> Json.parseInput(json)).getMessage();
    }

    private static String rulesError(String json) {
        return assertThrows(ValidationException.class, () -> Json.parseRules(json)).getMessage();
    }

    private static Boolean emitOf(String emitField) {
        String rule = "{ \"name\": \"WAGE_A\", \"period\": \"DAY\", " + emitField + "\"calc\": { \"type\": \"attendance\" } }";
        return Json.parseRules(rulesWith(rule)).wages().get(0).emit();
    }

    // loading

    @Test
    void readsInputAndRulesFromFiles(@TempDir Path directory) throws Exception {
        Path input = Files.writeString(directory.resolve("input.json"), INPUT);
        Path rules = Files.writeString(directory.resolve("rules.json"), rulesWith(ATTENDANCE_RULE));

        assertEquals(2, Json.readInput(input).days().size());
        assertEquals("WAGE_A", Json.readRules(rules).wages().get(0).name());
    }

    @Test
    void toleratesLeadingByteOrderMark() {
        assertEquals(2, Json.parseInput("\uFEFF" + INPUT).days().size());
        assertEquals(1, Json.parseRules("\uFEFF" + rulesWith(ATTENDANCE_RULE)).wages().size());
    }

    @Test
    void parsesInputWithIsoValues() {
        EvaluationInput input = Json.parseInput(INPUT);
        LocalDate monday = LocalDate.of(2026, 12, 14);
        LocalDate easter = LocalDate.of(2027, 3, 28);

        assertEquals(List.of(
                new DayInfo(monday, DayOfWeek.MONDAY, false, Duration.ofMinutes(450),
                        new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0))),
                new DayInfo(easter, DayOfWeek.SUNDAY, true, Duration.ZERO, null)), input.days());
        assertEquals(List.of(new AttendanceInterval(monday, LocalTime.of(7, 47), LocalTime.of(16, 13))),
                input.intervals());
    }

    @Test
    void parsesAllCalculationTypesInDeclarationOrder() {
        RuleSet rules = Json.parseRules("""
                { "wages": [
                  { "name": "ATT", "period": "DAY", "emit": false, "calc": { "type": "attendance" } },
                  { "name": "OUT", "period": "DAY", "calc": { "type": "outsideWindow" } },
                  { "name": "OVER", "period": "DAY", "calc": { "type": "excess", "of": "ATT", "threshold": "EXPECTED" } },
                  { "name": "COPY", "period": "DAY", "when": { "weekdays": ["SUNDAY"], "publicHoliday": false },
                    "calc": { "type": "ref", "of": "ATT" } },
                  { "name": "ATT_WEEK", "period": "WEEK", "calc": { "type": "sum", "of": "ATT" } },
                  { "name": "OVER_WEEK", "period": "WEEK", "calc": { "type": "excess", "of": "ATT_WEEK", "threshold": "PT40H" } },
                  { "name": "NET", "period": "WEEK", "calc": { "type": "subtract", "from": "OVER_WEEK", "minus": ["ATT_WEEK"] } }
                ] }
                """);
        List<WageRule> wages = rules.wages();

        assertEquals(List.of("ATT", "OUT", "OVER", "COPY", "ATT_WEEK", "OVER_WEEK", "NET"),
                wages.stream().map(WageRule::name).toList());
        assertEquals(new Attendance(), wages.get(0).calc());
        assertEquals(new OutsideWindow(), wages.get(1).calc());
        assertEquals(new Excess("ATT", Threshold.EXPECTED), wages.get(2).calc());
        assertEquals(new Ref("ATT"), wages.get(3).calc());
        assertEquals(new Sum("ATT"), wages.get(4).calc());
        assertEquals(new Excess("ATT_WEEK", new Threshold(Duration.ofHours(40))), wages.get(5).calc());
        assertEquals(new Subtract("OVER_WEEK", List.of("ATT_WEEK")), wages.get(6).calc());
        assertEquals(PeriodType.WEEK, wages.get(6).period());
        assertEquals(List.of(DayOfWeek.SUNDAY), wages.get(3).when().weekdays());
    }

    @Test
    void parsesEmitVariants() {
        assertEquals(Boolean.TRUE, emitOf(""));
        assertEquals(Boolean.TRUE, emitOf("\"emit\": true, "));
        assertEquals(Boolean.FALSE, emitOf("\"emit\": false, "));
        assertEquals(Boolean.TRUE, emitOf("\"emit\": null, "));
        assertThrows(ValidationException.class, () -> emitOf("\"emit\": \"false\", "));
        assertThrows(ValidationException.class, () -> emitOf("\"emit\": \"yes\", "));
    }

    @Test
    void distinguishesOmittedAndFalsePublicHolidayCondition() {
        RuleSet rules = Json.parseRules(rulesWith(
                "{ \"name\": \"ANY\", \"period\": \"DAY\", \"when\": { \"weekdays\": [\"SUNDAY\"] },"
                        + " \"calc\": { \"type\": \"attendance\" } }",
                "{ \"name\": \"REGULAR\", \"period\": \"DAY\", \"when\": { \"weekdays\": [\"SUNDAY\"], \"publicHoliday\": false },"
                        + " \"calc\": { \"type\": \"attendance\" } }"));
        LocalDate easter = LocalDate.of(2027, 3, 28);
        DayInfo holidaySunday = new DayInfo(easter, DayOfWeek.SUNDAY, true, Duration.ZERO, null);

        assertNull(rules.wages().get(0).when().publicHoliday());
        assertEquals(Boolean.FALSE, rules.wages().get(1).when().publicHoliday());
        assertTrue(rules.wages().get(0).appliesTo(holidaySunday));
        assertTrue(!rules.wages().get(1).appliesTo(holidaySunday));
    }

    @Test
    void toleratesJavaTimeArrayFormsForDatesAndTimes() {
        EvaluationInput input = Json.parseInput(
                inputWithDay(DAY_FIELDS.replace("\"2026-12-14\"", "[2026, 12, 14]"))
                        .replace("\"intervals\": []",
                                "\"intervals\": [ { \"date\": \"2026-12-14\", \"start\": [7, 30], \"end\": \"08:00\" } ]"));

        assertEquals(LocalDate.of(2026, 12, 14), input.days().get(0).date());
        assertEquals(LocalTime.of(7, 30), input.intervals().get(0).start());
    }

    // invalid documents

    @Test
    void rejectsUnknownCalculationType() {
        String error = rulesError(rulesWith("{ \"name\": \"WAGE_A\", \"period\": \"DAY\", \"calc\": { \"type\": \"foo\" } }"));

        assertTrue(error.startsWith("wages[0].calc: "), error);
        assertTrue(error.contains("foo"), error);
    }

    @Test
    void rejectsMissingCalculationType() {
        assertTrue(rulesError(rulesWith("{ \"name\": \"WAGE_A\", \"period\": \"DAY\", \"calc\": { \"of\": \"X\" } }"))
                .contains("missing type id"));
    }

    @Test
    void rejectsUnknownProperty() {
        String error = rulesError(rulesWith(
                "{ \"name\": \"WAGE_A\", \"period\": \"DAY\", \"emitt\": false, \"calc\": { \"type\": \"attendance\" } }"));

        assertTrue(error.startsWith("wages[0].emitt: "), error);
    }

    @Test
    void rejectsMalformedTrailingAndDuplicateContent() {
        inputError("{ \"days\": [");
        inputError("{ \"days\": [], \"intervals\": [] } trailing");
        inputError("{ \"days\": [], \"days\": [], \"intervals\": [] }");
    }

    @Test
    void reportsConstructorValidationWithPath() {
        String json = "{ \"days\": [ { " + DAY_FIELDS + " }, "
                + "{ \"date\": \"2026-12-15\", \"weekday\": \"TUESDAY\", \"expectedDuration\": \"PT0S\" } ], \"intervals\": [] }";

        assertEquals("days[1]: publicHoliday is required", inputError(json));
    }

    @Test
    void rejectsWeekdayNotMatchingDate() {
        assertTrue(inputError(inputWithDay(DAY_FIELDS.replace("MONDAY", "SUNDAY"))).contains("does not match"));
    }

    @Test
    void rejectsSubMinutePrecision() {
        inputError(inputWithDay(DAY_FIELDS).replace("\"intervals\": []",
                "\"intervals\": [ { \"date\": \"2026-12-14\", \"start\": \"07:00:30\", \"end\": \"08:00\" } ]"));
        inputError(inputWithDay(DAY_FIELDS.replace("PT0S", "PT8H30S")));
        rulesError(rulesWith(ATTENDANCE_RULE,
                "{ \"name\": \"WAGE_B\", \"period\": \"DAY\", \"calc\": { \"type\": \"excess\", \"of\": \"WAGE_A\", \"threshold\": \"PT8H30S\" } }"));
    }

    @Test
    void rejectsValuesOfTheWrongJsonType() {
        inputError(inputWithDay(DAY_FIELDS.replace("\"PT0S\"", "480")));
        inputError(inputWithDay(DAY_FIELDS.replace("\"2026-12-14\"", "20000")));
        inputError(inputWithDay(DAY_FIELDS.replace("\"publicHoliday\": false", "\"publicHoliday\": 1")));
        inputError(inputWithDay(DAY_FIELDS.replace("\"publicHoliday\": false", "\"publicHoliday\": \"true\"")));
        inputError(inputWithDay(DAY_FIELDS.replace("\"publicHoliday\": false", "\"publicHoliday\": \"\"")));
        inputError(inputWithDay(DAY_FIELDS.replace("\"MONDAY\"", "1")));
        rulesError(rulesWith("{ \"name\": 5, \"period\": \"DAY\", \"calc\": { \"type\": \"attendance\" } }"));
        rulesError(rulesWith("{ \"name\": true, \"period\": \"DAY\", \"calc\": { \"type\": \"attendance\" } }"));
        rulesError(rulesWith(ATTENDANCE_RULE,
                "{ \"name\": \"WAGE_B\", \"period\": \"DAY\", \"calc\": { \"type\": \"ref\", \"of\": 5 } }"));
    }

    @Test
    void rejectsMissingRequiredRuleFields() {
        assertTrue(rulesError(rulesWith("{ \"period\": \"DAY\", \"calc\": { \"type\": \"attendance\" } }"))
                .contains("name is required"));
        assertTrue(rulesError(rulesWith("{ \"name\": \"WAGE_A\", \"calc\": { \"type\": \"attendance\" } }"))
                .contains("period is required"));
        assertTrue(rulesError(rulesWith("{ \"name\": \"WAGE_A\", \"period\": \"DAY\" }"))
                .contains("calc is required"));
    }

    @Test
    void rejectsInvalidValues() {
        rulesError(rulesWith(ATTENDANCE_RULE,
                "{ \"name\": \"WAGE_B\", \"period\": \"DAY\", \"calc\": { \"type\": \"excess\", \"of\": \"WAGE_A\", \"threshold\": \"8 hours\" } }"));
        rulesError(rulesWith("{ \"name\": \"WAGE_A\", \"period\": \"YEAR\", \"calc\": { \"type\": \"attendance\" } }"));
        rulesError(rulesWith("{ \"name\": \"WAGE_A\", \"period\": \"DAY\", \"when\": { \"weekdays\": [\"monday\"] },"
                + " \"calc\": { \"type\": \"attendance\" } }"));
        inputError(inputWithDay(DAY_FIELDS.replace("\"MONDAY\"", "\"monday\"")));
        inputError(inputWithDay(DAY_FIELDS.replace("2026-12-14", "2026-13-45")));
    }

    @Test
    void acceptsOnlyStringThresholds() {
        String expected = "{ \"name\": \"WAGE_B\", \"period\": \"DAY\", \"calc\": { \"type\": \"excess\", \"of\": \"WAGE_A\", \"threshold\": %s } }";

        assertEquals(new Excess("WAGE_A", Threshold.EXPECTED),
                Json.parseRules(rulesWith(ATTENDANCE_RULE, expected.formatted("\"EXPECTED\""))).wages().get(1).calc());
        assertEquals(new Excess("WAGE_A", new Threshold(Duration.ofHours(8))),
                Json.parseRules(rulesWith(ATTENDANCE_RULE, expected.formatted("\"PT8H\""))).wages().get(1).calc());

        for (String objectForm : List.of("{}", "{ \"fixed\": null }", "{ \"fixed\": \"PT8H\" }")) {
            String error = rulesError(rulesWith(ATTENDANCE_RULE, expected.formatted(objectForm)));
            assertTrue(error.startsWith("wages[1].calc.threshold: "), error);
        }
    }

    @Test
    void reportsCrossRuleErrors() {
        String error = rulesError(rulesWith(
                "{ \"name\": \"WAGE_B\", \"period\": \"DAY\", \"calc\": { \"type\": \"ref\", \"of\": \"WAGE_A\" } }",
                ATTENDANCE_RULE));

        assertTrue(error.contains("defined later"), error);
    }

    @Test
    void rejectsNullDocument() {
        inputError("null");
    }

    // error classification

    @Test
    void classifiesMappingDefinitionAndUnexpectedConstructorFailuresAsInternalErrors() {
        JavaType type = TypeFactory.defaultInstance().constructType(EvaluationInput.class);
        InvalidDefinitionException definition =
                InvalidDefinitionException.from((JsonParser) null, "bad definition", type);
        ValueInstantiationException instantiation =
                ValueInstantiationException.from(null, "constructor failed", type, new NullPointerException());

        assertInstanceOf(IllegalStateException.class, Json.translate(definition));
        assertInstanceOf(IllegalStateException.class, Json.translate(instantiation));
        assertSame(instantiation, Json.translate(instantiation).getCause());
    }

    @Test
    void findsValidationExceptionAnywhereInCauseChain() {
        JavaType type = TypeFactory.defaultInstance().constructType(EvaluationInput.class);
        ValueInstantiationException wrapped = ValueInstantiationException.from(null, "constructor failed", type,
                new RuntimeException(new ValidationException("deep problem")));

        RuntimeException translated = Json.translate(wrapped);

        assertInstanceOf(ValidationException.class, translated);
        assertEquals("deep problem", translated.getMessage());
    }
}
