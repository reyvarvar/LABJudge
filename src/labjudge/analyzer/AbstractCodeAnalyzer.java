package labjudge.analyzer;

import java.util.List;

public abstract class AbstractCodeAnalyzer implements CodeAnalyzer {
    private final List<AnalysisRule> rules;
    protected AbstractCodeAnalyzer(List<AnalysisRule> rules) { this.rules = List.copyOf(rules); }
    protected final List<AnalysisRule> rules() { return rules; }
}
