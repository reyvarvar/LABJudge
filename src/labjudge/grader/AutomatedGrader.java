package labjudge.grader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import labjudge.model.GradingResult;
import labjudge.model.GradingStatus;
import labjudge.model.Project;
import labjudge.model.TestCase;
import labjudge.model.TestOutcome;

public final class AutomatedGrader {
    public static GradingResult grade(Project project, String main, List<TestCase> cases, boolean approved)
            throws IOException, InterruptedException {
        Path directory = Files.createTempDirectory("labjudge-classes-");
        try {
            var compilation = JavaCompilerService.compile(project, directory);
            var results = new ArrayList<TestOutcome>();
            for (TestCase test : cases) {
                if (!compilation.success()) results.add(empty(test, GradingStatus.COMPILE_ERROR));
                else if (!approved) results.add(empty(test, GradingStatus.NOT_EXECUTED));
                else results.add(ProgramRunner.run(directory, main, test));
            }
            return new GradingResult(compilation, List.copyOf(results));
        } finally {
            try (var paths = Files.walk(directory)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static TestOutcome empty(TestCase test, GradingStatus status) {
        return new TestOutcome(test.name(), status, "", "", test.weight());
    }
}
