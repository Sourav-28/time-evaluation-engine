package timeeval;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.MalformedInputException;
import java.nio.file.AccessDeniedException;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiFunction;
import timeeval.domain.EvaluationInput;
import timeeval.domain.Period;
import timeeval.engine.EvaluationResult;
import timeeval.engine.Evaluator;
import timeeval.io.Json;
import timeeval.rules.RuleSet;

/** Command-line entry point: evaluates an input file against a rule file and prints the wages as JSON. */
public final class App {

    static final String USAGE = """
            Usage: java -jar time-eval.jar --rules <rules.json> --input <input.json>
                   java -jar time-eval.jar --help

            Evaluates attendance data against configurable wage rules and prints the
            calculated wages as JSON on standard output. Warnings and errors are
            written to standard error.

            Options:
              --rules <file>   JSON rule configuration (required)
              --input <file>   JSON attendance and day information (required)
              -h, --help       Show this help; cannot be combined with other arguments

            The options may be given in either order. File paths that contain spaces
            must be quoted. A path must not start with '-'; write ./-name.json instead.

            Exit codes:
              0  success
              1  invalid arguments, input or configuration, unreadable file,
                 or no complete period to evaluate
              2  internal error
            """;

    private static final String HINT = "Use --help for usage.";

    private App() {
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        return run(args, out, err, new Evaluator()::evaluate);
    }

    static int run(String[] args, PrintStream out, PrintStream err,
                   BiFunction<EvaluationInput, RuleSet, EvaluationResult> evaluator) {
        try {
            if (isHelp(args)) {
                out.print(USAGE);
                out.flush();
                return 0;
            }
            Arguments arguments = parse(args);
            RuleSet rules = loadRules(arguments.rules());
            EvaluationInput input = loadInput(arguments.input());

            EvaluationResult result = evaluator.apply(input, rules);
            for (Period period : result.incompletePeriods()) {
                err.println("warning: incomplete " + period.type() + " " + period.start() + " to "
                        + period.end() + " skipped; not every date has day information");
            }
            if (result.completePeriods().isEmpty()) {
                err.println("error: no complete period to evaluate for any configured period type");
                return 1;
            }
            String json = Json.writeWages(result.wages());
            out.println(json);
            out.flush();
            return 0;
        } catch (ValidationException e) {
            err.println("error: " + e.getMessage());
            return 1;
        } catch (RuntimeException e) {
            err.println("internal error: " + e);
            e.printStackTrace(err);
            return 2;
        }
    }

    private record Arguments(Path rules, Path input) {
    }

    /** Help is only recognised as the single argument; combined with anything else it is an error. */
    private static boolean isHelp(String[] args) {
        List<String> arguments = List.of(args);
        if (!arguments.contains("--help") && !arguments.contains("-h")) {
            return false;
        }
        if (arguments.size() != 1) {
            throw new ValidationException("--help cannot be combined with other arguments\n" + HINT);
        }
        return true;
    }

    private static Arguments parse(String[] args) {
        Path rules = null;
        Path input = null;
        for (int i = 0; i < args.length; i++) {
            String option = args[i];
            if (!option.equals("--rules") && !option.equals("--input")) {
                throw new ValidationException((option.startsWith("-") ? "unknown option: " : "unexpected argument: ")
                        + option + "\n" + HINT);
            }
            if (i + 1 >= args.length || args[i + 1].startsWith("-")) {
                throw new ValidationException("missing file path after " + option + "\n" + HINT);
            }
            String text = args[++i];
            if (text.isBlank()) {
                throw new ValidationException("file path after " + option + " must not be blank\n" + HINT);
            }
            Path file = toPath(text);
            if (option.equals("--rules")) {
                rules = unique(rules, file, option);
            } else {
                input = unique(input, file, option);
            }
        }
        if (rules == null || input == null) {
            throw new ValidationException("both --rules and --input are required\n" + HINT);
        }
        return new Arguments(rules, input);
    }

    private static Path unique(Path current, Path value, String option) {
        if (current != null) {
            throw new ValidationException("duplicate option: " + option + "\n" + HINT);
        }
        return value;
    }

    private static Path toPath(String text) {
        try {
            return Path.of(text);
        } catch (InvalidPathException e) {
            throw new ValidationException("invalid file path: " + text);
        }
    }

    private static RuleSet loadRules(Path file) {
        try {
            return Json.readRules(file);
        } catch (IOException e) {
            throw unreadable("rules", file, e);
        } catch (ValidationException e) {
            throw new ValidationException("invalid rules file " + file + ": " + e.getMessage());
        }
    }

    private static EvaluationInput loadInput(Path file) {
        try {
            return Json.readInput(file);
        } catch (IOException e) {
            throw unreadable("input", file, e);
        } catch (ValidationException e) {
            throw new ValidationException("invalid input file " + file + ": " + e.getMessage());
        }
    }

    private static ValidationException unreadable(String kind, Path file, IOException e) {
        String reason;
        if (e instanceof NoSuchFileException) {
            reason = "file not found";
        } else if (e instanceof AccessDeniedException) {
            reason = "access denied";
        } else if (e instanceof MalformedInputException) {
            reason = "not valid UTF-8 text";
        } else {
            reason = e.getMessage();
        }
        return new ValidationException("cannot read " + kind + " file " + file + ": " + reason);
    }
}
