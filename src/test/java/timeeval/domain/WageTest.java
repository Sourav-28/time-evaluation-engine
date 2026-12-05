package timeeval.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class WageTest {

    private static final Period MONDAY = Period.containing(PeriodType.DAY, LocalDate.of(2026, 12, 14));

    @Test
    void createsWageWithPositiveOrZeroAmount() {
        Wage wage = new Wage("WAGE_A", MONDAY, Duration.ofHours(2));
        Wage zero = new Wage("WAGE_A", MONDAY, Duration.ZERO);

        assertEquals("WAGE_A", wage.name());
        assertEquals(MONDAY, wage.period());
        assertEquals(Duration.ofHours(2), wage.amount());
        assertEquals(Duration.ZERO, zero.amount());
    }

    @Test
    void rejectsInvalidAmounts() {
        assertThrows(IllegalArgumentException.class,
                () -> new Wage("WAGE_A", MONDAY, Duration.ofHours(-1)));
        assertThrows(IllegalArgumentException.class,
                () -> new Wage("WAGE_A", MONDAY, Duration.ofHours(1).plusSeconds(30)));
        assertThrows(IllegalArgumentException.class,
                () -> new Wage("WAGE_A", MONDAY, Duration.ofHours(1).plusNanos(1)));
    }

    @Test
    void rejectsMissingOrBlankFields() {
        assertThrows(NullPointerException.class, () -> new Wage(null, MONDAY, Duration.ZERO));
        assertThrows(NullPointerException.class, () -> new Wage("WAGE_A", null, Duration.ZERO));
        assertThrows(NullPointerException.class, () -> new Wage("WAGE_A", MONDAY, null));
        assertThrows(IllegalArgumentException.class, () -> new Wage(" ", MONDAY, Duration.ZERO));
    }
}
