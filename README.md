# Time Evaluation Engine

A small Java command-line application that evaluates attendance data against configurable rules and produces **wages**. In this project a wage is a named amount of time, not a monetary value.

- **Data and rules are separate.** One JSON file describes what happened (days and attendance). Another describes the policy (which wages exist and how they are calculated). Changing the policy needs no code change and no rebuild.
- **Daily, weekly and monthly evaluation** is configured per wage.
- **All five assignment scenarios** are covered by the supplied examples and automated tests: attendance without gaps, daily overtime, time outside the expected window, Sunday and public holiday work, and daily/weekly overtime reconciliation.

## Prerequisites and build

- JDK 17 or later (verified with JDK 17.0.4)
- Apache Maven (verified with 3.9.16)
- Network access on the first build, so that Maven can download dependencies

From the repository root:

```
mvn clean test      # compile and run all tests
mvn clean package   # run all tests and build the executable JAR
```

`target/time-eval.jar` is the executable JAR and contains the runtime dependencies (Jackson). The build also leaves `target/original-time-eval.jar`, an intermediate artifact without dependencies that is not meant to be run. Warnings from the shade plugin about overlapping `LICENSE`, `NOTICE` and `MANIFEST.MF` resources are expected.

## Quick start

```
java -jar target/time-eval.jar --rules examples/daily/rules.json --input examples/daily/input.json
java -jar target/time-eval.jar --help
```

The result is a JSON array on standard output.

To try your own data or policy, copy an example, edit the JSON and pass the new paths. No rebuild is needed; rebuild only after changing Java sources.

```
java -jar target/time-eval.jar --rules my-rules.json --input my-input.json
```

Both options are required and may be given in either order. Quote paths that contain spaces. A path must not start with `-` (write `./-name.json`). `--help` or `-h` must be the only argument; combined with anything else it is an error.

## Input format

```json
{
  "days": [
    {
      "date": "2026-12-14",
      "weekday": "MONDAY",
      "publicHoliday": false,
      "expectedDuration": "PT8H",
      "expectedWindow": { "start": "08:00", "end": "17:00" }
    },
    {
      "date": "2026-12-20",
      "weekday": "SUNDAY",
      "publicHoliday": false,
      "expectedDuration": "PT0S"
    }
  ],
  "intervals": [
    { "date": "2026-12-14", "start": "07:30", "end": "12:00" },
    { "date": "2026-12-14", "start": "12:30", "end": "17:00" }
  ]
}
```

Both `days` and `intervals` are required; either may be an empty array.

**`days`** - one entry per date to be evaluated.

| Field | Required | Meaning |
|---|---|---|
| `date` | yes | `YYYY-MM-DD`; each date at most once |
| `weekday` | yes | `MONDAY` ... `SUNDAY`; must match the date |
| `publicHoliday` | yes | `true` or `false`, supplied by the caller |
| `expectedDuration` | yes | Expected working time; ISO-8601 duration, not negative |
| `expectedWindow` | if `expectedDuration` is positive | `start` and `end` times, `start` before `end` |

`expectedDuration` and `expectedWindow` are independent. The duration says **how much** work is expected and is used for overtime. The window says **when** it is expected and is used for time outside the window. For example, 8 hours may be expected within a 9-hour window. A day with no expected work (`PT0S`) may omit the window.

**`intervals`** - actual attendance. Each has a `date`, `start` and `end` with `start` before `end`. A day may have several intervals; gaps between them are not counted (above: 4h30m + 4h30m = 9h). Every interval date must have an entry in `days`. A day without intervals is valid and means no attendance.

**Values.** Times are `HH:mm`. Durations are ISO-8601 strings such as `PT8H`, `PT30M`, `PT7H30M` or `PT0S`. The application works with whole-minute precision, so times and durations with non-zero seconds or fractions of a second are rejected.

## Rule configuration

```json
{
  "wages": [
    { "name": "ATTENDANCE", "period": "DAY", "emit": false,
      "calc": { "type": "attendance" } },
    { "name": "OVERTIME_DAILY", "period": "DAY",
      "calc": { "type": "excess", "of": "ATTENDANCE", "threshold": "EXPECTED" } },
    { "name": "OUTSIDE_WINDOW", "period": "DAY",
      "calc": { "type": "outsideWindow" } },
    { "name": "SUNDAY_WORK", "period": "DAY",
      "when": { "weekdays": ["SUNDAY"], "publicHoliday": false },
      "calc": { "type": "ref", "of": "ATTENDANCE" } },
    { "name": "ATTENDANCE_WEEK", "period": "WEEK",
      "calc": { "type": "sum", "of": "ATTENDANCE" } },
    { "name": "OVERTIME_WEEKLY", "period": "WEEK",
      "calc": { "type": "excess", "of": "ATTENDANCE_WEEK", "threshold": "PT40H" } }
  ]
}
```

Run with the input above, this produces five daily wages. It also prints one warning, because the input does not cover the whole week, so the two weekly wages are not evaluated.

| Property | Required | Meaning |
|---|---|---|
| `name` | yes | Unique wage name, used in the output and in references |
| `period` | yes | `DAY`, `WEEK` or `MONTH` |
| `calc` | yes | One calculation block (below) |
| `when` | no | Day condition; `DAY` rules only |
| `emit` | no | `false` hides the wage from the output; default `true` (`null` counts as omitted) |

**Order matters.** Rules are evaluated in the order written, and a rule may refer only to rules **above** it. Wage names have no built-in meaning; all of them are chosen in the configuration.

### Calculation blocks

| `type` | Properties | Result | Rule period | Referenced period |
|---|---|---|---|---|
| `attendance` | none | Sum of the day's interval durations | `DAY` | - |
| `outsideWindow` | none | Attendance outside the expected window | `DAY` | - |
| `ref` | `of` | Copy of another wage | any | same as the rule |
| `sum` | `of` | Total of a daily wage over the week or month | `WEEK`, `MONTH` | `DAY` |
| `excess` | `of`, `threshold` | `of` minus the threshold, at least zero | any | same as the rule |
| `subtract` | `from`, `minus` (non-empty array) | `from` minus all `minus` wages, at least zero | any | same as the rule |

Example: `{ "type": "subtract", "from": "GROSS", "minus": ["DAILY_TOTAL"] }`

**Thresholds** are a string: either a fixed ISO-8601 duration such as `"PT40H"`, or `"EXPECTED"`, which is the sum of `expectedDuration` over all dates of the rule's period (one day, week or month).

### Conditions and holiday precedence

`when` may contain `weekdays` (non-empty array; any one may match) and `publicHoliday` (`true` or `false`). If both are present, both must match. An absent field means no restriction, so omitting `publicHoliday` is different from setting it to `false`.

Holiday precedence over Sunday is not built into the code. It is expressed by two rules whose conditions cannot both be true (excerpt from the `wages` array in `examples/daily/rules.json`):

```json
{ "name": "HOLIDAY_WORK", "period": "DAY", "when": { "publicHoliday": true },
  "calc": { "type": "ref", "of": "ATTENDANCE" } },
{ "name": "SUNDAY_WORK", "period": "DAY", "when": { "weekdays": ["SUNDAY"], "publicHoliday": false },
  "calc": { "type": "ref", "of": "ATTENDANCE" } }
```

### Zero, skipped and hidden

- **Zero** is a calculated result (for example, no overtime). When the rule's `emit` is `true`, it appears in the output as `PT0S`.
- **Skipped** means the rule's condition did not match. Nothing is output. `ref` and `excess` of a skipped wage are skipped, as is `subtract` when `from` is skipped. A skipped `minus` entry and skipped days in a `sum` count as zero.
- **Hidden** (`emit: false`) wages are calculated and can be referenced, but are not output.

### Strictness

Unknown properties, duplicate keys, trailing content and unknown calculation types are rejected. Values must have their proper JSON type (no `"true"` for `true`, no numbers for durations or names). Enum values are upper case. Files are read as UTF-8; a byte order mark is accepted. One tolerated alternative form: dates and times may also be written as arrays (`[2026,12,14]`, `[8,30]`).

## Assignment examples

### Daily wages (scenarios 1 to 4)

```
java -jar target/time-eval.jar --rules examples/daily/rules.json --input examples/daily/input.json
```

27 wages (h:mm; "-" means not in the output):

| Date | Expected | Attendance | Daily overtime | Outside window | Holiday work | Sunday work |
|---|---|---|---|---|---|---|
| Mon 2026-12-14 | 8:00 | 8:30 | 0:30 | 1:00 | - | - |
| Tue 2026-12-15 | 8:00 | 7:56 | 0:00 | 0:13 | - | - |
| Wed 2026-12-16 | 6:00 | 7:00 | 1:00 | 1:00 | - | - |
| Thu 2026-12-17 | 8:00 | 2:00 | 0:00 | 2:00 | - | - |
| Fri 2026-12-18 | 8:00 | 0:00 | 0:00 | 0:00 | - | - |
| Sun 2026-12-20 | 0:00 | 4:00 | 4:00 | 4:00 | - | 4:00 |
| Fri 2026-12-25 (holiday) | 0:00 | 3:00 | 3:00 | 3:00 | 3:00 | - |
| Sun 2027-03-28 (holiday) | 0:00 | 4:00 | 4:00 | 4:00 | 4:00 | - |

- Monday's attendance has a gap (07:00-11:00, 12:00-16:30), which is not counted.
- Thursday's attendance lies entirely outside the window.
- 28 March 2027 is both a Sunday and a holiday: of the two, only holiday work is produced.

### Weekly reconciliation (scenario 5)

Daily overtime above 8 hours on Monday to Friday; weekly overtime above 40 hours counting all seven days, reduced by the daily overtime of that week.

```
java -jar target/time-eval.jar --rules examples/reconciliation/rules.json --input examples/reconciliation/input-a.json
java -jar target/time-eval.jar --rules examples/reconciliation/rules.json --input examples/reconciliation/input-b.json
```

| Example | Hours Mon-Sun | Attendance | Daily overtime | Gross weekly overtime | Remaining weekly overtime |
|---|---|---|---|---|---|
| A | 10, 10, 8, 8, 6, 0, 0 | 42h | 4h | 2h | **0h** |
| B | 9, 9, 8, 8, 8, 4, 0 | 46h | 2h | 6h | **4h** |

Each run outputs 6 wages: `OVERTIME_DAILY` for Monday to Friday and one `OVERTIME_WEEKLY` (the remaining amount). Daily overtime is not modified by reconciliation; the weekly wage is derived from it.

`rules-verbose.json` is the same policy with every intermediate wage visible (`ATTENDANCE`, `ATTENDANCE_WEEK`, `OVERTIME_DAILY_WEEK`, `OVERTIME_WEEKLY_GROSS`), giving 16 wages:

```
java -jar target/time-eval.jar --rules examples/reconciliation/rules-verbose.json --input examples/reconciliation/input-a.json
java -jar target/time-eval.jar --rules examples/reconciliation/rules-verbose.json --input examples/reconciliation/input-b.json
```

In these rules, hours worked on a weekday public holiday still count towards daily overtime. To exclude them, add `"publicHoliday": false` to the condition of `OVERTIME_DAILY`.

### Monthly aggregation

```
java -jar target/time-eval.jar --rules examples/monthly/rules.json --input examples/monthly/input-february-2027.json
```

February 2027 consists of four complete weeks, with 9 hours worked on each of its 20 weekdays. The 6 output wages are four weekly attendance totals of 45h, monthly attendance of 180h and monthly overtime of 20h. The overtime is measured against the month's expected duration of 160h (20 days of 8h), which comes from the input and is not itself an output wage.

## Output and error handling

One wage from the output of reconciliation example B:

```json
[
  {
    "name" : "OVERTIME_WEEKLY",
    "period" : {
      "type" : "WEEK",
      "start" : "2026-12-14",
      "end" : "2026-12-20"
    },
    "amount" : "PT4H",
    "minutes" : 240
  }
]
```

| Field | Meaning |
|---|---|
| `name` | Wage name from the configuration |
| `period.type` | `DAY`, `WEEK` or `MONTH` |
| `period.start`, `period.end` | First and last date of the period, both inclusive |
| `amount` | ISO-8601 duration |
| `minutes` | The same amount as an integer number of minutes |

Wages are ordered by rule order, then chronologically. Non-ASCII characters are written as `\uXXXX` escapes.

Standard output carries only the JSON result (or the help text). Warnings and errors go to standard error.

| Exit code | Meaning |
|---|---|
| 0 | Success. Warnings may have been printed. |
| 1 | Invalid arguments, input or configuration; unreadable file; or no complete period to evaluate |
| 2 | Internal error |

- An incomplete week or month produces one warning and is skipped:
  `warning: incomplete WEEK 2026-12-14 to 2026-12-20 skipped; not every date has day information`
- If evaluation succeeds but every result is hidden or skipped, the output is an empty array and the exit code is 0.
- If there is no complete period at all (for example, `days` is empty), nothing is written to standard output and the exit code is 1.
- Input errors name the file and the location, for example
  `error: invalid input file my-input.json: days[0]: publicHoliday is required`
- Cross-rule errors (unknown, forward or self-references, period mismatches, duplicate names) are reported together.

## Architecture and design

```mermaid
flowchart LR
    R[rules.json] --> J[io.Json]
    I[input.json] --> J
    J --> RS[rules.RuleSet]
    J --> IN[domain.EvaluationInput]
    RS --> E[engine.Evaluator]
    IN --> E
    E --> C[calc blocks]
    C -->|read| X[engine.EvaluationContext]
    X -->|read| L[(engine.WageLedger)]
    E -->|write once| L
    E --> O[io.Json]
    O --> S[JSON on stdout]
```

| Package | Responsibility |
|---|---|
| `timeeval.domain` | Validated input data, calendar periods and the output wage |
| `timeeval.calc` | The calculation blocks and thresholds |
| `timeeval.rules` | Rule model, day conditions and cross-rule validation |
| `timeeval.engine` | Evaluation order, read-only calculation context and result storage |
| `timeeval.io` | JSON reading and writing |
| `timeeval.App` | Command-line arguments, messages and exit codes |

The shared validation helpers (`Require`, `ValidationException`) are in the root package.

**Main decisions**

- **Policy is configuration.** The production engine does not hardcode business wage names or scenario-specific calculation pipelines; each scenario is a composition of generic blocks defined in JSON.
- **Six composable blocks instead of an expression language.** They cover the required scenarios, are individually testable, and allow every configuration to be validated before evaluation.
- **Sealed `Calc` interface.** Each block holds its own arithmetic and period constraints, so the evaluator needs no type switch. The set of blocks is closed: adding one means a new record, the `permits` list and its JSON type name.
- **Backward-only references instead of a dependency graph.** Cycles are impossible, and execution order is what the author wrote. The cost is that rules must be ordered by hand.
- **Rule-first evaluation.** A rule is computed for all its periods before the next one starts, so every referenced result already exists.
- **Write-once ledger.** A result can never be overwritten, which guarantees that weekly reconciliation cannot change daily overtime.
- **Zero, skipped and missing are distinct.** The first two are normal outcomes; a missing result is a programming error and fails loudly.
- **Validated, immutable data.** Invalid input and configuration objects cannot be constructed, so the calculation code does not re-check them.
- **`java.time` types.** `Duration`, `LocalDate` and `LocalTime` avoid floating-point hours and hand-written calendar arithmetic.
- **JSON handling is isolated.** Domain, rule and engine classes carry no JSON annotations; in the model, only `Calc` and `Threshold` do.
- **Plain command-line application.** The task needs no server, persistence or framework. The only runtime dependency is Jackson.

## Testing

```
mvn clean test
```

The suite has 242 JUnit 5 tests, all passing:

| Area | Covers |
|---|---|
| Domain | Input validation, immutability, interval and window arithmetic, period boundaries and completeness |
| Calculation blocks | Each block and threshold, including skipped, zero and missing operands |
| Rules | Conditions, references and period compatibility |
| Engine | Result storage, evaluation order, incomplete periods, and the five assignment scenarios end to end |
| JSON | Parsing, strictness, error messages and output format |
| Command line | Arguments, streams, exit codes, and the files in `examples/` run through the application entry point |

The JUnit tests do not launch the packaged JAR; the commands above can be used to check it. Independent AI-assisted reviews and black-box comparisons of the application's output were also carried out. They are not part of this repository.

## Assumptions, limitations and trade-offs

These are deliberate scope decisions for a time-boxed assignment.

**Input assumptions**
- One employee per run.
- Intervals lie within a single day and do not overlap. Overlap is **not checked**; overlapping intervals would be counted twice.
- No overnight shifts, and an interval cannot end at `24:00`.
- Times are local wall-clock times; time zones and daylight-saving changes are not considered.
- The caller supplies public holidays. The holiday flag does not change `expectedDuration` by itself.
- Whole-minute precision.

**Periods**
- Weeks run Monday to Sunday; months are calendar months.
- A week or month is evaluated only if every one of its dates has day information. Otherwise it is skipped with a warning.
- A date without day information is not the same as a date without attendance.
- Periods with no dates in the input are not generated, and warnings concern only period types that the rules use.

**Rules**
- A positive expected duration requires an expected window.
- On a day without a window, all attendance counts as outside the window.
- The expected duration is not required to fit inside the window.
- Aggregation is from days to weeks or months. **Week-to-month aggregation is intentionally unsupported**, because weeks cross month boundaries and any split would be a business policy of its own.
- Rules are not reordered automatically.

**Not implemented:** overlap detection, overnight intervals, multiple employees, week-to-month allocation and a user interface. The assignment does not require them.

## AI-assisted development

AI tools were used for architecture exploration, implementation assistance, test development and independent code reviews. The implementation was developed incrementally, with human approval of each step, review of design decisions, automated testing and personal verification.
