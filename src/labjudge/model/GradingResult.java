package labjudge.model;

import java.util.List;

public record GradingResult(CompilationResult compilation, List<TestOutcome> outcomes) {
    public double correctness() {
        int total = outcomes.stream().mapToInt(TestOutcome::weight).sum();
        if (total == 0) return 0;
        return 100.0 * outcomes.stream().filter(o -> o.status() == GradingStatus.ACCEPTED)
                .mapToInt(TestOutcome::weight).sum() / total;
    }
}
