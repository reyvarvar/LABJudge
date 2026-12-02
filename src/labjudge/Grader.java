package labjudge;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.tools.*;

final class Grader {
    private static final int OUTPUT_LIMIT = 128 * 1024;
    enum Status { ACCEPTED, WRONG_ANSWER, COMPILE_ERROR, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED,
        OUTPUT_LIMIT_EXCEEDED, CANCELLED, NOT_EXECUTED }

    interface OutputComparator { boolean matches(String actual, String expected); }
    enum Comparison implements OutputComparator {
        EXACT, IGNORE_TRAILING_WHITESPACE, NORMALIZED_WHITESPACE;
        @Override public boolean matches(String actual, String expected) {
            return normalize(actual).equals(normalize(expected));
        }
        private String normalize(String value) {
            return switch (this) {
                case EXACT -> value;
                case IGNORE_TRAILING_WHITESPACE -> value.replace("\r\n", "\n")
                        .replaceAll("(?m)[ \\t]+$", "").stripTrailing();
                case NORMALIZED_WHITESPACE -> value.strip().replaceAll("\\s+", " ");
            };
        }
    }

    record TestCase(String name, String input, String output, long timeoutMs, int weight, Comparison comparison) {
        TestCase {
            if (name.isBlank() || timeoutMs < 1 || timeoutMs > 120_000 || weight < 1 || weight > 100)
                throw new IllegalArgumentException("Use a name, timeout between 1 and 120000 ms, and weight 1–100.");
        }
    }

    record Outcome(String name, Status status, String stdout, String stderr, int weight) {}
    static final class CompilationException extends IOException {
        CompilationException(String message) { super(message); }
    }

    static final class ExecutionTimeoutException extends IOException {
        ExecutionTimeoutException(long timeoutMs) { super("Execution exceeded " + timeoutMs + " ms"); }
    }

    record Compilation(boolean success, List<String> diagnostics) {}
    record Result(Compilation compilation, List<Outcome> outcomes) {
        double correctness() {
            int total = outcomes.stream().mapToInt(Outcome::weight).sum();
            if (total == 0) return 0;
            return 100.0 * outcomes.stream().filter(o -> o.status() == Status.ACCEPTED)
                    .mapToInt(Outcome::weight).sum() / total;
        }
    }

    static Result grade(Project project, String main, List<TestCase> cases, boolean approved)
            throws IOException, InterruptedException {
        Path directory = Files.createTempDirectory("labjudge-classes-");
        try {
            var compilation = compile(project, directory);
            var results = new ArrayList<Outcome>();
            for (TestCase test : cases) {
                if (!compilation.success()) results.add(empty(test, Status.COMPILE_ERROR));
                else if (!approved) results.add(empty(test, Status.NOT_EXECUTED));
                else results.add(run(directory, main, test));
            }
            return new Result(compilation, List.copyOf(results));
        } finally {
            try (var paths = Files.walk(directory)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static Compilation compile(Project project, Path output) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new CompilationException("Run LabJudge with a full JDK");
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            var inputs = project.sources().entrySet().stream()
                    .map(e -> new Analysis.Source(e.getKey(), e.getValue())).toList();
            boolean success = compiler.getTask(null, files, diagnostics,
                    List.of("--release", "17", "-proc:none", "-classpath", output.toString(), "-d", output.toString()),
                    null, inputs).call();
            return new Compilation(success, diagnostics.getDiagnostics().stream().map(d ->
                    d.getKind() + " " + (d.getSource() == null ? "" : d.getSource().getName())
                    + ":" + d.getLineNumber() + " " + d.getMessage(Locale.ROOT)).toList());
        }
    }

    private static Outcome run(Path directory, String main, TestCase test) throws IOException, InterruptedException {
        if (main == null || !main.matches("[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*"
                + "(?:\\.[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*)*"))
            throw new IOException("Enter a fully qualified main class.");
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var builder = new ProcessBuilder(java, "-Xmx64m", "-Dfile.encoding=UTF-8", "-cp",
                directory.toString(), main).directory(directory.toFile());
        builder.environment().clear();
        Process process = builder.start();
        ExecutorService io = Executors.newFixedThreadPool(3);
        var stdout = io.submit(() -> capture(process.getInputStream(), process));
        var stderr = io.submit(() -> capture(process.getErrorStream(), process));
        io.submit(() -> {
            try (var input = process.getOutputStream()) {
                input.write(test.input().getBytes(StandardCharsets.UTF_8));
            } catch (IOException ignored) {
                // The program may exit without consuming all input.
            }
        });
        try {
            if (!process.waitFor(test.timeoutMs(), TimeUnit.MILLISECONDS)) throw new ExecutionTimeoutException(test.timeoutMs());
            Capture out = stdout.get(1, TimeUnit.SECONDS), err = stderr.get(1, TimeUnit.SECONDS);
            Status status = out.truncated() || err.truncated() ? Status.OUTPUT_LIMIT_EXCEEDED
                    : process.exitValue() != 0 ? Status.RUNTIME_ERROR
                    : test.comparison().matches(out.text(), test.output()) ? Status.ACCEPTED : Status.WRONG_ANSWER;
            return new Outcome(test.name(), status, out.text(), err.text(), test.weight());
        } catch (ExecutionTimeoutException ex) {
            return new Outcome(test.name(), Status.TIME_LIMIT_EXCEEDED, "", ex.getMessage(), test.weight());
        } catch (ExecutionException | TimeoutException ex) {
            return new Outcome(test.name(), Status.RUNTIME_ERROR, "", ex.getMessage(), test.weight());
        } finally {
            kill(process);
            io.shutdownNow();
            process.waitFor(1, TimeUnit.SECONDS);
        }
    }

    private record Capture(String text, boolean truncated) {}

    private static Capture capture(InputStream stream, Process process) throws IOException {
        try (stream) {
            byte[] bytes = stream.readNBytes(OUTPUT_LIMIT + 1);
            boolean truncated = bytes.length > OUTPUT_LIMIT;
            if (truncated) kill(process);
            return new Capture(new String(bytes, 0, Math.min(bytes.length, OUTPUT_LIMIT), StandardCharsets.UTF_8),
                    truncated);
        }
    }

    private static void kill(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private static Outcome empty(TestCase test, Status status) {
        return new Outcome(test.name(), status, "", "", test.weight());
    }
}
