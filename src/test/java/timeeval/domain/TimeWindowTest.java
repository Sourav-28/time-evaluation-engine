package timeeval.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import timeeval.ValidationException;

class TimeWindowTest {

    @Test
    void createsValidWindow() {
        TimeWindow window = new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0));

        assertEquals(LocalTime.of(8, 0), window.start());
        assertEquals(LocalTime.of(17, 0), window.end());
    }

    @Test
    void rejectsStartEqualToEnd() {
        assertThrows(ValidationException.class,
                () -> new TimeWindow(LocalTime.of(8, 0), LocalTime.of(8, 0)));
    }

    @Test
    void rejectsStartAfterEnd() {
        assertThrows(ValidationException.class,
                () -> new TimeWindow(LocalTime.of(17, 0), LocalTime.of(8, 0)));
    }

    @Test
    void rejectsTimesWithSeconds() {
        assertThrows(ValidationException.class,
                () -> new TimeWindow(LocalTime.of(8, 0, 15), LocalTime.of(17, 0)));
        assertThrows(ValidationException.class,
                () -> new TimeWindow(LocalTime.of(8, 0), LocalTime.of(17, 0, 0, 500)));
    }
}
