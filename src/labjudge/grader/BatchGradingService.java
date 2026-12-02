package labjudge.grader;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Executors;
import labjudge.analyzer.QualityAnalyzer;
import labjudge.exception.InvalidSubmissionException;
import labjudge.model.AnalysisResult;
import labjudge.model.EvidenceStatus;
import labjudge.model.GradingResult;
import labjudge.model.OopEvidence;
import labjudge.model.Project;
import labjudge.model.QualityCategory;
import labjudge.model.Rubric;
import labjudge.model.SimilarityDocument;
import labjudge.model.SubmissionGrade;
import labjudge.model.TestCase;

public final class BatchGradingService {
    public static List<SubmissionGrade> grade(List<Path> submissions, String main, List<TestCase> cases,
                           boolean approved, Rubric rubric, Map<QualityCategory, Integer> weights,
                           Set<String> topics, ProgressListener progress) throws InterruptedException {
        var executor = Executors.newFixedThreadPool(Math.max(1, Math.min(4, submissions.size())));
        var completion = new ExecutorCompletionService<SubmissionGrade>(executor);
        try {
            for (Path path : submissions) completion.submit(() -> {
                try {
                    Project project;
                    try { project = Project.load(path); }
                    catch (java.io.IOException ex) { throw new InvalidSubmissionException(path, ex); }
                    AnalysisResult analysis = new QualityAnalyzer().analyze(project);
                    GradingResult result = AutomatedGrader.grade(project, main, cases, approved);
                    Boolean compiled = result.compilation().success();
                    Double functional = approved && !cases.isEmpty() ? result.correctness() : null;
                    int quality = analysis.score(compiled, weights);
                    int oop = topics.isEmpty() ? 0 : (int) Math.round(100.0 * analysis.evidence().stream()
                            .filter(e -> e.status() == EvidenceStatus.DETECTED && topics.contains(e.topic()))
                            .map(OopEvidence::topic).distinct().count() / topics.size());
                    int reliability = analysis.scores(compiled).get(QualityCategory.RELIABILITY);
                    int available = (functional == null ? 0 : rubric.functional()) + rubric.quality()
                            + (topics.isEmpty() ? 0 : rubric.oop()) + rubric.reliability();
                    double points = (functional == null ? 0 : functional * rubric.functional())
                            + quality * rubric.quality() + oop * rubric.oop() + reliability * rubric.reliability();
                    return new SubmissionGrade(path, functional, available == 0 ? null : points / available,
                            quality, oop, reliability, String.join("\n", result.compilation().diagnostics()),
                            documents(project, analysis, path.toAbsolutePath().normalize() + "/"));
                } catch (java.io.IOException | RuntimeException ex) {
                    return new SubmissionGrade(path, null, null, 0, 0, 0, ex.toString(), List.of());
                }
            });
            var rows = new ArrayList<SubmissionGrade>();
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

    public static List<SimilarityDocument> documents(Project project, AnalysisResult result, String prefix) {
        return project.sources().entrySet().stream().map(entry -> new SimilarityDocument(prefix + entry.getKey(),
                entry.getValue(), result.structures().getOrDefault(entry.getKey(), List.of()), prefix)).toList();
    }
}
