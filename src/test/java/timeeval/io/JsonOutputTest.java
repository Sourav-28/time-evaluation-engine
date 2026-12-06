package timeeval.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;
import timeeval.domain.Wage;

class JsonOutputTest {

    private static final ObjectMapper READER = new ObjectMapper();

    private static Wage wage(String name, PeriodType type, LocalDate date, Duration amount) {
        return new Wage(name, Period.containing(type, date), amount);
    }

    @Test
    void writesNamePeriodAmountAndIntegerMinutes() throws Exception {
        String json = Json.writeWages(List.of(
                wage("WAGE_A", PeriodType.DAY, LocalDate.of(2026, 12, 14), Duration.ofMinutes(510)),
                wage("WAGE_B", PeriodType.WEEK, LocalDate.of(2026, 12, 16), Duration.ofHours(4))));

        JsonNode root = READER.readTree(json);
        JsonNode day = root.get(0);
        JsonNode week = root.get(1);

        assertEquals("WAGE_A", day.get("name").asText());
        assertEquals("DAY", day.get("period").get("type").asText());
        assertEquals("2026-12-14", day.get("period").get("start").asText());
        assertEquals("2026-12-14", day.get("period").get("end").asText());
        assertEquals("PT8H30M", day.get("amount").asText());
        assertTrue(day.get("minutes").isIntegralNumber());
        assertEquals(510, day.get("minutes").asLong());
        assertEquals("WEEK", week.get("period").get("type").asText());
        assertEquals("2026-12-14", week.get("period").get("start").asText());
        assertEquals("2026-12-20", week.get("period").get("end").asText());
        assertEquals(240, week.get("minutes").asLong());
    }

    @Test
    void writesZeroAmountsAndEmptyListAsValidJson() throws Exception {
        JsonNode zero = READER.readTree(Json.writeWages(
                List.of(wage("WAGE_A", PeriodType.DAY, LocalDate.of(2026, 12, 14), Duration.ZERO)))).get(0);
        JsonNode empty = READER.readTree(Json.writeWages(List.of()));

        assertEquals("PT0S", zero.get("amount").asText());
        assertEquals(0, zero.get("minutes").asLong());
        assertTrue(empty.isArray());
        assertEquals(0, empty.size());
    }

    @Test
    void escapesNonAsciiCharacters() throws Exception {
        String json = Json.writeWages(List.of(
                wage("WÄHRUNG", PeriodType.DAY, LocalDate.of(2026, 12, 14), Duration.ZERO)));

        assertTrue(json.chars().allMatch(c -> c < 128), json);
        assertEquals("WÄHRUNG", READER.readTree(json).get(0).get("name").asText());
    }

    @Test
    void preservesWageOrder() throws Exception {
        JsonNode root = READER.readTree(Json.writeWages(List.of(
                wage("WAGE_B", PeriodType.DAY, LocalDate.of(2026, 12, 15), Duration.ZERO),
                wage("WAGE_A", PeriodType.DAY, LocalDate.of(2026, 12, 14), Duration.ZERO))));

        assertEquals("WAGE_B", root.get(0).get("name").asText());
        assertEquals("WAGE_A", root.get(1).get("name").asText());
    }
}
