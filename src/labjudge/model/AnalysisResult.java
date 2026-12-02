package labjudge.model;

import com.sun.source.tree.Tree;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public record AnalysisResult(List<CodeIssue> findings, List<OopEvidence> evidence, List<JavaType> types,
                             List<MethodMetric> metrics, Map<String, List<Tree.Kind>> structures) {
    public AnalysisResult {
        findings = List.copyOf(findings);
        evidence = List.copyOf(evidence);
        types = List.copyOf(types);
        metrics = List.copyOf(metrics);
        var sequences = new java.util.TreeMap<String, List<Tree.Kind>>();
        structures.forEach((name, kinds) -> sequences.put(name, List.copyOf(kinds)));
        structures = java.util.Collections.unmodifiableMap(sequences);
    }

    public Map<QualityCategory, Integer> scores(Boolean compiled) {
        var scores = new EnumMap<QualityCategory, Integer>(QualityCategory.class);
        for (QualityCategory c : QualityCategory.values()) {
            if (c == QualityCategory.CORRECTNESS) {
                if (compiled != null) scores.put(c, compiled ? 100 : 0);
                continue;
            }
            int penalty = findings.stream().filter(f -> f.category() == c)
                    .mapToInt(f -> deduction(f.severity())).sum();
            scores.put(c, Math.max(0, 100 - penalty));
        }
        return scores;
    }

    public int score(Boolean compiled, Map<QualityCategory, Integer> weights) {
        var scores = scores(compiled);
        int total = scores.keySet().stream().mapToInt(weights::get).sum();
        return total == 0 ? 0 : (int) Math.round(scores.entrySet().stream()
                .mapToDouble(e -> e.getValue() * weights.get(e.getKey())).sum() / total);
    }

    public static int deduction(Severity severity) {
        return switch (severity) {
            case INFO -> 0;
            case LOW -> 2;
            case MEDIUM -> 5;
            case HIGH -> 10;
            case CRITICAL -> 20;
        };
    }

    public static final Map<QualityCategory, Integer> WEIGHTS = Map.of(QualityCategory.CORRECTNESS, 25,
            QualityCategory.MAINTAINABILITY, 25, QualityCategory.OOP, 20, QualityCategory.RELIABILITY, 15,
            QualityCategory.READABILITY, 15);
}
