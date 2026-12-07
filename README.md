# Time Evaluation Engine

A Java application that evaluates employee attendance using configurable rules. A wage represents a calculated duration, not a monetary amount.

The application supports:

- Attendance calculation excluding breaks.
- Daily overtime calculation.
- Attendance outside expected working hours.
- Sunday and public holiday work, with holiday precedence in the supplied rules.
- Weekly overtime reconciliation without double-counting daily overtime.
- Monthly aggregation.

## Technologies

- Java 17
- Maven
- Jackson for JSON processing
- JUnit 5 for testing

## Build and run

From the project root, build the executable JAR:

```bash
mvn clean package
```

Run the daily example:

```bash
java -jar target/time-eval.jar --rules examples/daily/rules.json --input examples/daily/input.json
```

The application accepts two JSON files: employee attendance data (`--input`) and calculation rules (`--rules`). Both can be modified without rebuilding the application.

## Input format

Example `input.json`:

```json
{
  "days": [
    {
      "date": "2026-12-14",
      "weekday": "MONDAY",
      "publicHoliday": false,
      "expectedDuration": "PT8H",
      "expectedWindow": { "start": "08:00", "end": "17:00" }
    }
  ],
  "intervals": [
    { "date": "2026-12-14", "start": "07:30", "end": "12:00" },
    { "date": "2026-12-14", "start": "12:30", "end": "17:00" }
  ]
}
```

`days` defines the expected schedule and holiday information. `intervals` contains actual attendance. Gaps between intervals are excluded from working time.

`expectedDuration` defines how much work is expected; `expectedWindow` defines when it is expected. Durations use ISO-8601 format, such as `PT8H` (8 hours), `PT30M` (30 minutes) and `PT0S` (zero).

## Rule configuration

Example `rules.json`:

```json
{
  "wages": [
    {
      "name": "ATTENDANCE",
      "period": "DAY",
      "calc": { "type": "attendance" }
    },
    {
      "name": "OVERTIME_DAILY",
      "period": "DAY",
      "calc": {
        "type": "excess",
        "of": "ATTENDANCE",
        "threshold": "EXPECTED"
      }
    }
  ]
}
```

The engine provides six reusable calculation blocks:

| Block | Purpose | Supported periods |
|---|---|---|
| `attendance` | Sum attendance intervals | DAY |
| `outsideWindow` | Calculate attendance outside the expected window | DAY |
| `ref` | Reference an earlier wage using `of` | DAY, WEEK, MONTH |
| `sum` | Aggregate a daily wage using `of` | WEEK, MONTH |
| `excess` | Calculate the amount above a threshold using `of` and `threshold` | DAY, WEEK, MONTH |
| `subtract` | Subtract wages using `from` and a non-empty `minus` array, with a minimum result of zero | DAY, WEEK, MONTH |

Rules have unique names and are evaluated in declaration order. References must point to earlier rules of the same period, except `sum`, which references a daily rule. Thresholds can be fixed durations (e.g. `PT40H`) or `EXPECTED`, the total expected duration for the period.

Optional `when` conditions restrict daily rules by `weekdays` and/or `publicHoliday`. If both are specified, both must match. Holiday precedence is configured by excluding public holidays from the Sunday rule. Optional `emit: false` hides intermediate results without preventing their use by later rules.

## Example output

For the sample input and rules above, attendance is 9 hours and daily overtime is 1 hour:

```json
[
  {
    "name": "ATTENDANCE",
    "period": {
      "type": "DAY",
      "start": "2026-12-14",
      "end": "2026-12-14"
    },
    "amount": "PT9H",
    "minutes": 540
  },
  {
    "name": "OVERTIME_DAILY",
    "period": {
      "type": "DAY",
      "start": "2026-12-14",
      "end": "2026-12-14"
    },
    "amount": "PT1H",
    "minutes": 60
  }
]
```

Results are ordered by rule and then by date. Period dates are inclusive. Calculated zero results are included unless hidden; skipped results are omitted. JSON results go to stdout and warnings/errors to stderr. Exit codes: `0` success, `1` invalid arguments/input/configuration, unreadable file or no complete period, `2` internal error.

## Assignment examples

### Daily calculations

```bash
java -jar target/time-eval.jar --rules examples/daily/rules.json --input examples/daily/input.json
```

Covers attendance, daily overtime, outside-window work and Sunday/public holiday precedence. Produces 27 wages.

### Weekly overtime reconciliation

```bash
java -jar target/time-eval.jar --rules examples/reconciliation/rules.json --input examples/reconciliation/input-a.json
java -jar target/time-eval.jar --rules examples/reconciliation/rules.json --input examples/reconciliation/input-b.json
```

| Result | Example A | Example B |
|---|---:|---:|
| Weekly attendance | 42h | 46h |
| Daily overtime total | 4h | 2h |
| Gross weekly overtime | 2h | 6h |
| Remaining weekly overtime | 0h | 4h |

Weekly overtime is reduced by the daily overtime already calculated, without modifying daily results. Use `examples/reconciliation/rules-verbose.json` instead of `rules.json` to display intermediate wages.

### Monthly aggregation

```bash
java -jar target/time-eval.jar --rules examples/monthly/rules.json --input examples/monthly/input-february-2027.json
```

Expected results: four weekly attendance totals of 45h, monthly attendance of 180h and monthly overtime of 20h against an expected duration of 160h.

## Architecture

| Package / class | Responsibility |
|---|---|
| `domain` | Employee data, time intervals, periods and wages |
| `calc` | Reusable calculation blocks |
| `rules` | Rule configuration and validation |
| `engine` | Rule evaluation and result storage |
| `io` | JSON reading and writing |
| `App` | Command-line entry point |

Business policies are defined in JSON rather than hardcoded into the engine. A sealed `Calc` interface separates individual calculations from evaluation logic. Backward-only rule references prevent circular dependencies and keep execution predictable. A write-once wage ledger preserves earlier results, ensuring that weekly reconciliation cannot overwrite daily overtime. Immutable domain models and Java time types simplify validation and time arithmetic.

## Testing

```bash
mvn clean test
```

The project contains 242 passing JUnit tests covering domain validation, time arithmetic, period handling, calculation blocks, rule validation, JSON processing, assignment scenarios and CLI behaviour. Additional manual and independent black-box verification was performed.

## Assumptions and limitations

- One employee per execution; attendance intervals are assumed non-overlapping (not checked).
- Intervals must be within one day, with whole-minute precision. Overnight shifts and `24:00` are unsupported. Times are local, without time zone or daylight-saving adjustments.
- Public holiday information is provided in the input.
- A positive expected duration requires an expected window. If no window is supplied on a zero-expected-duration day, all attendance counts as outside the window.
- Weeks run Monday to Sunday; months follow the calendar. Every date in an aggregate period requires day information, even if attendance is zero. Incomplete periods are skipped with warnings; entirely absent periods are not generated.
- Aggregation is supported from days to weeks or months, not from weeks to months.
- Overlap detection, multiple employees and a graphical interface are outside the implemented scope.

## AI-assisted development

AI tools were used for architecture exploration, implementation assistance, test development and code reviews. Development was performed incrementally with human approval of design decisions, automated testing and personal verification.
