package timeeval.rules;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static timeeval.domain.PeriodType.DAY;
import static timeeval.domain.PeriodType.MONTH;
import static timeeval.domain.PeriodType.WEEK;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import timeeval.ValidationException;
import timeeval.calc.Attendance;
import timeeval.calc.Sum;
import timeeval.domain.DayInfo;

class WageRuleTest {

    private static final Condition SUNDAYS = new Condition(List.of(DayOfWeek.SUNDAY), null);

    @Test
    void emitDefaultsToTrue() {
        assertEquals(Boolean.TRUE, new WageRule("WAGE_A", DAY, null, null, new Attendance()).emit());
        assertEquals(Boolean.TRUE, new WageRule("WAGE_A", DAY, null, true, new Attendance()).emit());
        assertEquals(Boolean.FALSE, new WageRule("WAGE_A", DAY, null, false, new Attendance()).emit());
    }

    @Test
    void rejectsMissingOrBlankRequiredFields() {
        assertThrows(ValidationException.class, () -> new WageRule(null, DAY, null, null, new Attendance()));
        assertThrows(ValidationException.class, () -> new WageRule(" ", DAY, null, null, new Attendance()));
        assertThrows(ValidationException.class, () -> new WageRule("WAGE_A", null, null, null, new Attendance()));
        assertThrows(ValidationException.class, () -> new WageRule("WAGE_A", DAY, null, null, null));
    }

    @Test
    void conditionsAreOnlySupportedForDayRules() {
        assertDoesNotThrow(() -> new WageRule("WAGE_A", DAY, SUNDAYS, null, new Attendance()));
        assertThrows(ValidationException.class, () -> new WageRule("WAGE_A", WEEK, SUNDAYS, null, new Sum("X")));
        assertThrows(ValidationException.class, () -> new WageRule("WAGE_A", MONTH, SUNDAYS, null, new Sum("X")));
    }

    @Test
    void appliesToFollowsCondition() {
        LocalDate sunday = LocalDate.of(2026, 12, 20);
        LocalDate monday = LocalDate.of(2026, 12, 14);
        DayInfo sundayInfo = new DayInfo(sunday, sunday.getDayOfWeek(), false, Duration.ZERO, null);
        DayInfo mondayInfo = new DayInfo(monday, monday.getDayOfWeek(), false, Duration.ZERO, null);
        WageRule conditional = new WageRule("WAGE_A", DAY, SUNDAYS, null, new Attendance());
        WageRule unconditional = new WageRule("WAGE_B", DAY, null, null, new Attendance());

        assertTrue(conditional.appliesTo(sundayInfo));
        assertFalse(conditional.appliesTo(mondayInfo));
        assertTrue(unconditional.appliesTo(mondayInfo));
    }
}
