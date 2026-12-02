package labjudge;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

final class Batch {
    interface ProgressListener { void completed(int count, int total); }
    static final class InvalidRubricException extends IllegalArgumentException {
        InvalidRubricException() { super("Rubric weights must be nonnegative and sum to 100."); }
    }
    static final class InvalidSubmissionException extends java.io.IOException {
        InvalidSubmissionException(Path path, Throwable cause) {
            super("Unable to read submission " + path + ": " + cause.getMessage(), cause);
        }
    }
    record Rubric(int functional, int quality, int oop, int reliability) {
        Rubric {
            if (functional < 0 || quality < 0 || oop < 0 || reliability < 0
                    || (long) functional + quality + oop + reliability != 100) throw new InvalidRubricException();
        }
    }
    record Row(Path submission, Double functional, Double score, int quality, int oop, int reliability,
               String details, List<Similarity.Document> documents) {}

    static List<Row> grade(List<Path> submissions, String main, List<Grader.TestCase> cases,
                           boolean approved, Rubric rubric, Map<Analysis.Category, Integer> weights,
                           Set<String> topics, ProgressListener progress) throws InterruptedException {
        var executor = Executors.newFixedThreadPool(Math.max(1, Math.min(4, submissions.size())));
        var completion = new ExecutorCompletionService<Row>(executor);
        try {
            for (Path path : submissions) completion.submit(() -> {
                try {
                    Project project;
                    try { project = Project.load(path); }
                    catch (java.io.IOException ex) { throw new InvalidSubmissionException(path, ex); }
                    Analysis.Result analysis = new Analysis.JavaAnalyzer().analyze(project);
                    Grader.Result result = Grader.grade(project, main, cases, approved);
                    Boolean compiled = result.compilation().success();
                    Double functional = approved && !cases.isEmpty() ? result.correctness() : null;
                    int quality = analysis.score(compiled, weights);
                    int oop = topics.isEmpty() ? 0 : (int) Math.round(100.0 * analysis.evidence().stream()
                            .filter(e -> e.status() == Analysis.Status.DETECTED && topics.contains(e.topic()))
                            .map(Analysis.Evidence::topic).distinct().count() / topics.size());
                    int reliability = analysis.scores(compiled).get(Analysis.Category.RELIABILITY);
                    int available = (functional == null ? 0 : rubric.functional()) + rubric.quality()
                            + (topics.isEmpty() ? 0 : rubric.oop()) + rubric.reliability();
                    double points = (functional == null ? 0 : functional * rubric.functional())
                            + quality * rubric.quality() + oop * rubric.oop() + reliability * rubric.reliability();
                    return new Row(path, functional, available == 0 ? null : points / available,
                            quality, oop, reliability, String.join("\n", result.compilation().diagnostics()),
                            documents(project, analysis, path.toAbsolutePath().normalize() + "/"));
                } catch (java.io.IOException | RuntimeException ex) {
                    return new Row(path, null, null, 0, 0, 0, ex.toString(), List.of());
                }
            });
            var rows = new ArrayList<Row>();
            for (int i = 0; i < submissions.size(); i++) {
                try { rows.add(completion.take().get()); }
                catch (ExecutionException ex) { throw new IllegalStateException(ex.getCause()); }
                progress.completed(i + 1, submissions.size());
            }
            rows.sort(Comparator.comparing(row -> row.submission().toString()));
            return rows;
        } finally {
            executor.shutdownNow();
        }
    }

    static List<Similarity.Document> documents(Project project, Analysis.Result result, String prefix) {
        return project.sources().entrySet().stream().map(entry -> new Similarity.Document(prefix + entry.getKey(),
                entry.getValue(), result.structures().getOrDefault(entry.getKey(), List.of()), prefix)).toList();
    }
}
