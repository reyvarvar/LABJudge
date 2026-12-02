package labjudge.model;

import java.time.Instant;

public record AnalysisSnapshot(Instant time, String project, int score, int findings) {}
