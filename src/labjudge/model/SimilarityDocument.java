package labjudge.model;

import java.util.List;

public record SimilarityDocument(String label, String code, List<?> structure, String submission) {
    public SimilarityDocument(String label, String code, List<?> structure) { this(label, code, structure, ""); }
}
