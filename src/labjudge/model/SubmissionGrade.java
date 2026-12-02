package labjudge.model;

import java.nio.file.Path;
import java.util.List;

public record SubmissionGrade(Path submission, Double functional, Double score, int quality, int oop, int reliability,
           String details, List<SimilarityDocument> documents) {}
