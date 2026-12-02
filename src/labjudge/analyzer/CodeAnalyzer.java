package labjudge.analyzer;

import java.io.IOException;
import labjudge.model.AnalysisResult;
import labjudge.model.Project;

public interface CodeAnalyzer { AnalysisResult analyze(Project project) throws IOException; }
