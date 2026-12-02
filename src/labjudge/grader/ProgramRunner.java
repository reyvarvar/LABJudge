package labjudge.grader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import labjudge.exception.ExecutionTimeoutException;
import labjudge.model.GradingStatus;
import labjudge.model.TestCase;
import labjudge.model.TestOutcome;

public final class ProgramRunner {
    private static final int OUTPUT_LIMIT = 128 * 1024;

    static TestOutcome run(Path directory, String main, TestCase test) throws IOException, InterruptedException {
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
            GradingStatus status = out.truncated() || err.truncated() ? GradingStatus.OUTPUT_LIMIT_EXCEEDED
                    : process.exitValue() != 0 ? GradingStatus.RUNTIME_ERROR
                    : test.comparison().matches(out.text(), test.output()) ? GradingStatus.ACCEPTED : GradingStatus.WRONG_ANSWER;
            return new TestOutcome(test.name(), status, out.text(), err.text(), test.weight());
        } catch (ExecutionTimeoutException ex) {
            return new TestOutcome(test.name(), GradingStatus.TIME_LIMIT_EXCEEDED, "", ex.getMessage(), test.weight());
        } catch (ExecutionException | TimeoutException ex) {
            return new TestOutcome(test.name(), GradingStatus.RUNTIME_ERROR, "", ex.getMessage(), test.weight());
        } finally {
            kill(process);
            io.shutdownNow();
            process.waitFor(1, TimeUnit.SECONDS);
        }
    }

    private record Capture(String text, boolean truncated) {}

    private static Capture capture(InputStream stream, Process process) throws IOException {
        try (stream) {
            var output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                int remaining = OUTPUT_LIMIT - output.size();
                output.write(buffer, 0, Math.min(count, remaining));
                if (count > remaining) {
                    kill(process);
                    return new Capture(output.toString(StandardCharsets.UTF_8), true);
                }
            }
            return new Capture(output.toString(StandardCharsets.UTF_8), false);
        }
    }

    private static void kill(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }
}
