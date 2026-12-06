package timeeval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Runs the submitted example files through the application so that they cannot drift from their documented results. */
class ExamplesTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode run(String rules, String input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code;
        try (PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
             PrintStream errStream = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            code = App.run(new String[] {"--rules", rules, "--input", input}, outStream, errStream);
        }
        assertEquals(0, code, err.toString(StandardCharsets.UTF_8));
        assertEquals("", err.toString(StandardCharsets.UTF_8));
        return MAPPER.readTree(out.toString(StandardCharsets.UTF_8));
    }

    private static List<JsonNode> wages(JsonNode root, String name) {
        List<JsonNode> matches = new ArrayList<>();
        root.forEach(wage -> {
            if (wage.get("name").asText().equals(name)) {
                matches.add(wage);
            }
        });
        return matches;
    }

    /** Minutes of the named wage for the period starting on the date; null if absent; fails on duplicates. */
    private static Long minutes(JsonNode root, String name, String start) {
        List<JsonNode> matches = wages(root, name).stream()
                .filter(wage -> wage.get("period").get("start").asText().equals(start))
                .toList();
        if (matches.size() > 1) {
            fail("duplicate wages for " + name + " starting " + start);
        }
        return matches.isEmpty() ? null : matches.get(0).get("minutes").asLong();
    }

    private static List<Long> minutesOf(JsonNode root, String name) {
        return wages(root, name).stream().map(wage -> wage.get("minutes").asLong()).toList();
    }

    @Test
    void dailyExample() throws Exception {
        JsonNode result = run("examples/daily/rules.json", "examples/daily/input.json");

        assertEquals(27, result.size());
        assertEquals(List.of(510L, 476L, 420L, 120L, 0L, 240L, 180L, 240L), minutesOf(result, "ATTENDANCE"));
        assertEquals(List.of(30L, 0L, 60L, 0L, 0L, 240L, 180L, 240L), minutesOf(result, "OVERTIME_DAILY"));
        assertEquals(List.of(60L, 13L, 60L, 120L, 0L, 240L, 180L, 240L), minutesOf(result, "OUTSIDE_WINDOW"));
        assertEquals(180L, minutes(result, "HOLIDAY_WORK", "2026-12-25"));
        assertEquals(240L, minutes(result, "HOLIDAY_WORK", "2027-03-28"));
        assertEquals(2, wages(result, "HOLIDAY_WORK").size());
        assertEquals(240L, minutes(result, "SUNDAY_WORK", "2026-12-20"));
        assertEquals(1, wages(result, "SUNDAY_WORK").size());
    }

    @Test
    void reconciliationExampleA() throws Exception {
        JsonNode result = run("examples/reconciliation/rules.json", "examples/reconciliation/input-a.json");

        assertEquals(6, result.size());
        assertEquals(List.of(120L, 120L, 0L, 0L, 0L), minutesOf(result, "OVERTIME_DAILY"));
        assertEquals(List.of(0L), minutesOf(result, "OVERTIME_WEEKLY"));
    }

    @Test
    void reconciliationExampleB() throws Exception {
        JsonNode result = run("examples/reconciliation/rules.json", "examples/reconciliation/input-b.json");

        assertEquals(6, result.size());
        assertEquals(List.of(60L, 60L, 0L, 0L, 0L), minutesOf(result, "OVERTIME_DAILY"));
        assertEquals(List.of(240L), minutesOf(result, "OVERTIME_WEEKLY"));
    }

    @Test
    void verboseReconciliationExampleA() throws Exception {
        JsonNode result = run("examples/reconciliation/rules-verbose.json", "examples/reconciliation/input-a.json");

        assertEquals(16, result.size());
        assertEquals(7, wages(result, "ATTENDANCE").size());
        assertEquals(List.of(120L, 120L, 0L, 0L, 0L), minutesOf(result, "OVERTIME_DAILY"));
        assertEquals(List.of(2520L), minutesOf(result, "ATTENDANCE_WEEK"));
        assertEquals(List.of(240L), minutesOf(result, "OVERTIME_DAILY_WEEK"));
        assertEquals(List.of(120L), minutesOf(result, "OVERTIME_WEEKLY_GROSS"));
        assertEquals(List.of(0L), minutesOf(result, "OVERTIME_WEEKLY"));
    }

    @Test
    void verboseReconciliationExampleB() throws Exception {
        JsonNode result = run("examples/reconciliation/rules-verbose.json", "examples/reconciliation/input-b.json");

        assertEquals(16, result.size());
        assertEquals(List.of(60L, 60L, 0L, 0L, 0L), minutesOf(result, "OVERTIME_DAILY"));
        assertEquals(List.of(2760L), minutesOf(result, "ATTENDANCE_WEEK"));
        assertEquals(List.of(120L), minutesOf(result, "OVERTIME_DAILY_WEEK"));
        assertEquals(List.of(360L), minutesOf(result, "OVERTIME_WEEKLY_GROSS"));
        assertEquals(List.of(240L), minutesOf(result, "OVERTIME_WEEKLY"));
    }

    @Test
    void monthlyExample() throws Exception {
        JsonNode result = run("examples/monthly/rules.json", "examples/monthly/input-february-2027.json");

        assertEquals(6, result.size());
        assertEquals(List.of(2700L, 2700L, 2700L, 2700L), minutesOf(result, "ATTENDANCE_WEEK"));
        assertEquals(List.of(10800L), minutesOf(result, "ATTENDANCE_MONTH"));
        assertEquals(List.of(1200L), minutesOf(result, "OVERTIME_MONTH"));
    }
}
