package timeeval.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import timeeval.domain.Period;
import timeeval.domain.PeriodType;

class WageKeyTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);

    private static Period day(LocalDate date) {
        return Period.containing(PeriodType.DAY, date);
    }

    @Test
    void equalKeysHaveEqualHashCodesAndWorkAsMapKeys() {
        WageKey first = new WageKey("WAGE_A", day(MONDAY));
        WageKey second = new WageKey("WAGE_A", day(LocalDate.of(2026, 12, 14)));
        Map<WageKey, String> map = new HashMap<>();
        map.put(first, "stored");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals("stored", map.get(second));
    }

    @Test
    void differentNamesProduceDifferentKeys() {
        assertNotEquals(new WageKey("WAGE_A", day(MONDAY)), new WageKey("WAGE_B", day(MONDAY)));
    }

    @Test
    void differentDatesProduceDifferentKeys() {
        assertNotEquals(new WageKey("WAGE_A", day(MONDAY)),
                new WageKey("WAGE_A", day(MONDAY.plusDays(1))));
    }

    @Test
    void differentPeriodTypesWithSameStartProduceDifferentKeys() {
        assertNotEquals(new WageKey("WAGE_A", day(MONDAY)),
                new WageKey("WAGE_A", Period.containing(PeriodType.WEEK, MONDAY)));
    }

    @Test
    void rejectsMissingOrBlankFields() {
        assertThrows(NullPointerException.class, () -> new WageKey(null, day(MONDAY)));
        assertThrows(NullPointerException.class, () -> new WageKey("WAGE_A", null));
        assertThrows(IllegalArgumentException.class, () -> new WageKey(" ", day(MONDAY)));
    }
}
