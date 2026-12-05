package timeeval.engine;

import static org.junit.jupiter.api.Assertions.fail;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import timeeval.domain.Wage;
import timeeval.io.Json;

/** Builds JSON evaluation documents and inspects evaluation results in end-to-end tests. */
final class EvaluationFixtures {

    private EvaluationFixtures() {
    }

    static String day(LocalDate date, boolean publicHoliday, String expected, String windowStart, String windowEnd) {
        String window = windowStart == null ? ""
                : ", \"expectedWindow\": { \"start\": \"" + windowStart + "\", \"end\": \"" + windowEnd + "\" }";
        return "{ \"date\": \"" + date + "\", \"weekday\": \"" + date.getDayOfWeek() + "\", \"publicHoliday\": "
                + publicHoliday + ", \"expectedDuration\": \"" + expected + "\"" + window + " }";
    }

    /** A working day expecting 8 hours between 08:00 and 17:00. */
    static String workday(LocalDate date) {
        return day(date, false, "PT8H", "08:00", "17:00");
    }

    /** A day without expected working time and without an expected window. */
    static String freeDay(LocalDate date, boolean publicHoliday) {
        return day(date, publicHoliday, "PT0S", null, null);
    }

    /** A workday from Monday to Friday, otherwise a free day. */
    static String standardDay(LocalDate date) {
        boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
        return weekend ? freeDay(date, false) : workday(date);
    }

    /** Standard days for every date from {@code from} to {@code to}, both inclusive. */
    static List<String> standardDays(LocalDate from, LocalDate to) {
        return from.datesUntil(to.plusDays(1)).map(EvaluationFixtures::standardDay).toList();
    }

    static String interval(LocalDate date, String start, String end) {
        return "{ \"date\": \"" + date + "\", \"start\": \"" + start + "\", \"end\": \"" + end + "\" }";
    }

    /** One interval per day starting at 08:00 with the given number of hours, Monday first; zero means none. */
    static List<String> workedWeek(LocalDate monday, int... hours) {
        List<String> intervals = new ArrayList<>();
        for (int i = 0; i < hours.length; i++) {
            if (hours[i] > 0) {
                intervals.add(interval(monday.plusDays(i), "08:00", LocalTime.of(8, 0).plusHours(hours[i]).toString()));
            }
        }
        return intervals;
    }

    static String input(List<String> days, List<String> intervals) {
        return "{ \"days\": [ " + String.join(", ", days) + " ], \"intervals\": [ "
                + String.join(", ", intervals) + " ] }";
    }

    static String rules(String... wages) {
        return "{ \"wages\": [ " + String.join(", ", wages) + " ] }";
    }

    static EvaluationResult evaluate(String rulesJson, String inputJson) {
        return new Evaluator().evaluate(Json.parseInput(inputJson), Json.parseRules(rulesJson));
    }

    /** Returns the amount of the named wage for the period starting at the date; fails on duplicates. */
    static Optional<Duration> amount(EvaluationResult result, String name, LocalDate start) {
        List<Wage> matches = result.wages().stream()
                .filter(wage -> wage.name().equals(name) && wage.period().start().equals(start))
                .toList();
        if (matches.size() > 1) {
            fail("duplicate wages for " + name + " starting " + start + ": " + matches);
        }
        return matches.stream().map(Wage::amount).findFirst();
    }

    static long count(EvaluationResult result, String name) {
        return result.wages().stream().filter(wage -> wage.name().equals(name)).count();
    }

    static Optional<Duration> hours(long hours) {
        return Optional.of(Duration.ofHours(hours));
    }

    static Optional<Duration> minutes(long minutes) {
        return Optional.of(Duration.ofMinutes(minutes));
    }
}
