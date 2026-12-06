package timeeval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import timeeval.domain.EvaluationInput;
import timeeval.engine.EvaluationResult;
import timeeval.rules.RuleSet;

class AppTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String ATTENDANCE =
            "{ \"name\": \"ATT\", \"period\": \"DAY\", \"calc\": { \"type\": \"attendance\" } }";
    private static final String HIDDEN_ATTENDANCE =
            "{ \"name\": \"ATT\", \"period\": \"DAY\", \"emit\": false, \"calc\": { \"type\": \"attendance\" } }";
    private static final String SUNDAY_ONLY = "{ \"name\": \"SUNDAY_ONLY\", \"period\": \"DAY\","
            + " \"when\": { \"weekdays\": [\"SUNDAY\"] }, \"calc\": { \"type\": \"ref\", \"of\": \"ATT\" } }";
    private static final String OVER_ONE_HOUR = "{ \"name\": \"OVER\", \"period\": \"DAY\","
            + " \"calc\": { \"type\": \"excess\", \"of\": \"ATT\", \"threshold\": \"PT1H\" } }";
    private static final String WEEKLY_ATTENDANCE =
            "{ \"name\": \"ATT_WEEK\", \"period\": \"WEEK\", \"calc\": { \"type\": \"sum\", \"of\": \"ATT\" } }";
    private static final String WEEKLY_COPY =
            "{ \"name\": \"ATT_WEEK_COPY\", \"period\": \"WEEK\", \"calc\": { \"type\": \"ref\", \"of\": \"ATT_WEEK\" } }";

    @TempDir
    Path dir;

    private record Result(int code, String out, String err) {
    }

    private static Result run(String... args) {
        return runWith(null, args);
    }

    private static Result runWith(BiFunction<EvaluationInput, RuleSet, EvaluationResult> evaluator, String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code;
        try (PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
             PrintStream errStream = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            code = evaluator == null
                    ? App.run(args, outStream, errStream)
                    : App.run(args, outStream, errStream, evaluator);
        }
        return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private Path write(String name, String content) throws IOException {
        return Files.writeString(dir.resolve(name), content);
    }

    private static String rules(String... wages) {
        return "{ \"wages\": [ " + String.join(", ", wages) + " ] }";
    }

    private static String day(LocalDate date) {
        return "{ \"date\": \"" + date + "\", \"weekday\": \"" + date.getDayOfWeek() + "\", \"publicHoliday\": false,"
                + " \"expectedDuration\": \"PT8H\", \"expectedWindow\": { \"start\": \"08:00\", \"end\": \"17:00\" } }";
    }

    private static String interval(LocalDate date, String start, String end) {
        return "{ \"date\": \"" + date + "\", \"start\": \"" + start + "\", \"end\": \"" + end + "\" }";
    }

    private static String input(List<String> days, List<String> intervals) {
        return "{ \"days\": [ " + String.join(", ", days) + " ], \"intervals\": [ "
                + String.join(", ", intervals) + " ] }";
    }

    private static List<String> days(LocalDate from, int count) {
        List<String> days = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            days.add(day(from.plusDays(i)));
        }
        return days;
    }

    private static JsonNode json(Result result) throws IOException {
        return MAPPER.readTree(result.out());
    }

    private static void assertFailure(Result result, int code, String fragment) {
        assertEquals(code, result.code(), result.err());
        assertEquals("", result.out());
        assertTrue(result.err().contains(fragment), result.err());
    }

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);

    // successful runs

    @Test
    void successfulRunWritesOnlyJsonToStdout() throws Exception {
        Path rules = write("rules.json", rules(ATTENDANCE));
        Path input = write("input.json", input(List.of(day(MONDAY)), List.of(interval(MONDAY, "08:00", "12:00"))));

        Result result = run("--rules", rules.toString(), "--input", input.toString());

        assertEquals(0, result.code());
        assertEquals("", result.err());
        JsonNode wages = json(result);
        assertEquals(1, wages.size());
        assertEquals("PT4H", wages.get(0).get("amount").asText());
    }

    @Test
    void optionsMayBeGivenInEitherOrder() throws Exception {
        Path rules = write("rules.json", rules(ATTENDANCE));
        Path input = write("input.json", input(List.of(day(MONDAY)), List.of(interval(MONDAY, "08:00", "12:00"))));

        Result rulesFirst = run("--rules", rules.toString(), "--input", input.toString());
        Result inputFirst = run("--input", input.toString(), "--rules", rules.toString());

        assertEquals(0, inputFirst.code());
        assertEquals(rulesFirst, inputFirst);
    }

    @Test
    void outputDescribesPeriodsAndIntegerMinutes() throws Exception {
        Path rules = write("rules.json", rules(ATTENDANCE, WEEKLY_ATTENDANCE));
        Path input = write("input.json", input(days(MONDAY, 7), List.of(interval(MONDAY, "08:00", "17:00"))));

        JsonNode wages = json(run("--rules", rules.toString(), "--input", input.toString()));
        JsonNode weekly = wages.get(wages.size() - 1);

        assertEquals("ATT_WEEK", weekly.get("name").asText());
        assertEquals("WEEK", weekly.get("period").get("type").asText());
        assertEquals("2026-12-14", weekly.get("period").get("start").asText());
        assertEquals("2026-12-20", weekly.get("period").get("end").asText());
        assertEquals("PT9H", weekly.get("amount").asText());
        assertTrue(weekly.get("minutes").isIntegralNumber());
        assertEquals(540, weekly.get("minutes").asLong());
    }

    @Test
    void outputKeepsZeroWagesAndExcludesSkippedAndHiddenOnes() throws Exception {
        Path rules = write("rules.json", rules(HIDDEN_ATTENDANCE, "{ \"name\": \"ATT_COPY\", \"period\": \"DAY\","
                + " \"calc\": { \"type\": \"ref\", \"of\": \"ATT\" } }", SUNDAY_ONLY));
        Path input = write("input.json", input(List.of(day(MONDAY)), List.of()));

        JsonNode wages = json(run("--rules", rules.toString(), "--input", input.toString()));

        assertEquals(1, wages.size());
        assertEquals("ATT_COPY", wages.get(0).get("name").asText());
        assertEquals(0, wages.get(0).get("minutes").asLong());
    }

    @Test
    void outputIsOrderedByRuleThenPeriod() throws Exception {
        LocalDate tuesday = MONDAY.plusDays(1);
        Path rules = write("rules.json", rules(ATTENDANCE, OVER_ONE_HOUR));
        Path input = write("input.json", input(List.of(day(tuesday), day(MONDAY)),
                List.of(interval(tuesday, "08:00", "10:00"), interval(MONDAY, "08:00", "11:00"))));

        JsonNode wages = json(run("--rules", rules.toString(), "--input", input.toString()));
        List<String> order = new ArrayList<>();
        wages.forEach(wage -> order.add(wage.get("name").asText() + "@" + wage.get("period").get("start").asText()));

        assertEquals(List.of("ATT@" + MONDAY, "ATT@" + tuesday, "OVER@" + MONDAY, "OVER@" + tuesday), order);
    }

    @Test
    void emptyWageListIsASuccessfulResult() throws Exception {
        Path rules = write("rules.json", rules(HIDDEN_ATTENDANCE));
        Path input = write("input.json", input(List.of(day(MONDAY)), List.of()));

        Result result = run("--rules", rules.toString(), "--input", input.toString());

        assertEquals(0, result.code());
        assertEquals("", result.err());
        assertTrue(json(result).isArray());
        assertEquals(0, json(result).size());
    }

    @Test
    void incompletePeriodsAreWarnedOncePerPeriodInOrder() throws Exception {
        Path rules = write("rules.json", rules(ATTENDANCE, WEEKLY_ATTENDANCE, WEEKLY_COPY));
        Path input = write("input.json", input(days(LocalDate.of(2026, 12, 1), 31), List.of()));

        Result result = run("--rules", rules.toString(), "--input", input.toString());
        List<String> warnings = result.err().lines().toList();

        assertEquals(0, result.code());
        assertEquals(2, warnings.size(), result.err());
        assertTrue(warnings.get(0).startsWith("warning: incomplete WEEK 2026-11-30 to 2026-12-06"), warnings.get(0));
        assertTrue(warnings.get(1).startsWith("warning: incomplete WEEK 2026-12-28 to 2027-01-03"), warnings.get(1));
        assertTrue(json(result).isArray());
    }

    @Test
    void noCompletePeriodsIsAnError() throws Exception {
        Path rules = write("rules.json", rules(ATTENDANCE));
        Path input = write("input.json", input(List.of(), List.of()));

        assertFailure(run("--rules", rules.toString(), "--input", input.toString()), 1,
                "no complete period to evaluate");
    }

    // help

    @Test
    void helpIsAStandaloneCommand() {
        for (String option : List.of("--help", "-h")) {
            Result result = run(option);

            assertEquals(0, result.code());
            assertEquals(App.USAGE, result.out());
            assertEquals("", result.err());
        }
    }

    @Test
    void helpCombinedWithOtherArgumentsIsAnError() {
        assertFailure(run("--help", "--rules", "r.json", "--input", "i.json"), 1, "cannot be combined");
        assertFailure(run("--rules", "r.json", "-h"), 1, "cannot be combined");
        assertFailure(run("-h", "--foo"), 1, "cannot be combined");
        assertFailure(run("--help", "--help"), 1, "cannot be combined");
    }

    // invalid arguments

    @Test
    void invalidArgumentsAreRejected() {
        record Case(String fragment, String... args) {
        }
        List<Case> cases = List.of(
                new Case("both --rules and --input are required"),
                new Case("both --rules and --input are required", "--rules", "r.json"),
                new Case("both --rules and --input are required", "--input", "i.json"),
                new Case("duplicate option: --rules", "--rules", "r.json", "--rules", "r2.json", "--input", "i.json"),
                new Case("duplicate option: --input", "--rules", "r.json", "--input", "i.json", "--input", "i2.json"),
                new Case("unknown option: --foo", "--foo"),
                new Case("unknown option: --foo", "--rules", "r.json", "--input", "i.json", "--foo"),
                new Case("unexpected argument: extra", "--rules", "r.json", "--input", "i.json", "extra"),
                new Case("missing file path after --rules", "--rules"),
                new Case("missing file path after --input", "--input"),
                new Case("missing file path after --rules", "--rules", "--input", "i.json"),
                new Case("missing file path after --input", "--input", "--rules", "r.json"),
                new Case("must not be blank", "--rules", "", "--input", "i.json"),
                new Case("must not be blank", "--rules", "   ", "--input", "i.json"),
                new Case("must not be blank", "--rules", "r.json", "--input", ""));

        for (Case c : cases) {
            Result result = run(c.args());

            assertFailure(result, 1, c.fragment());
            assertTrue(result.err().startsWith("error: "), result.err());
            assertTrue(result.err().contains("--help"), result.err());
        }
    }

    // unreadable and invalid files

    @Test
    void missingFilesAreReportedByName() throws Exception {
        Path rules = write("rules.json", rules(ATTENDANCE));
        Path input = write("input.json", input(List.of(day(MONDAY)), List.of()));
        Path missing = dir.resolve("missing.json");

        Result noRules = run("--rules", missing.toString(), "--input", input.toString());
        Result noInput = run("--rules", rules.toString(), "--input", missing.toString());

        assertFailure(noRules, 1, "cannot read rules file " + missing + ": file not found");
        assertFailure(noInput, 1, "cannot read input file " + missing + ": file not found");
    }

    @Test
    void syntacticallyMalformedFilesAreReportedByName() throws Exception {
        Path goodRules = write("rules.json", rules(ATTENDANCE));
        Path goodInput = write("input.json", input(List.of(day(MONDAY)), List.of()));
        Path badRules = write("bad-rules.json", "{ \"wages\": [");
        Path badInput = write("bad-input.json", "{ \"days\": [ }");

        assertFailure(run("--rules", badRules.toString(), "--input", goodInput.toString()), 1,
                "invalid rules file " + badRules);
        assertFailure(run("--rules", goodRules.toString(), "--input", badInput.toString()), 1,
                "invalid input file " + badInput);
    }

    @Test
    void invalidInputIsReportedWithFileAndLocation() throws Exception {
        Path rules = write("rules.json", rules(ATTENDANCE));
        Path input = write("input.json", "{ \"days\": [ { \"date\": \"2026-12-14\", \"weekday\": \"MONDAY\","
                + " \"expectedDuration\": \"PT0S\" } ], \"intervals\": [] }");

        Result result = run("--rules", rules.toString(), "--input", input.toString());

        assertFailure(result, 1, "invalid input file " + input + ": days[0]: publicHoliday is required");
    }

    @Test
    void invalidRulesAreReportedWithFileAndProblem() throws Exception {
        Path rules = write("rules.json", rules(
                "{ \"name\": \"COPY\", \"period\": \"DAY\", \"calc\": { \"type\": \"ref\", \"of\": \"ATT\" } }",
                ATTENDANCE));
        Path input = write("input.json", input(List.of(day(MONDAY)), List.of()));

        Result result = run("--rules", rules.toString(), "--input", input.toString());

        assertFailure(result, 1, "invalid rules file " + rules);
        assertTrue(result.err().contains("defined later"), result.err());
    }

    @Test
    void pathsWithSpacesAreSupported() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("my test files"));
        Path rules = Files.writeString(folder.resolve("my rules.json"), rules(ATTENDANCE));
        Path input = Files.writeString(folder.resolve("my input.json"), input(List.of(day(MONDAY)), List.of()));

        Result result = run("--rules", rules.toString(), "--input", input.toString());

        assertEquals(0, result.code(), result.err());
        assertEquals(1, json(result).size());
    }

    // internal errors

    @Test
    void internalErrorsExitWithTwoAndWriteNothingToStdout() throws Exception {
        Path rules = write("rules.json", rules(ATTENDANCE));
        Path input = write("input.json", input(List.of(day(MONDAY)), List.of()));

        Result result = runWith((in, ruleSet) -> {
            throw new IllegalStateException("simulated engine failure");
        }, "--rules", rules.toString(), "--input", input.toString());

        assertEquals(2, result.code());
        assertEquals("", result.out());
        assertTrue(result.err().startsWith("internal error: "), result.err());
        assertTrue(result.err().contains("simulated engine failure"), result.err());
        assertFalse(result.err().startsWith("error:"));
    }
}
