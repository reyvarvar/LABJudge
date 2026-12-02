package labjudge.similarity;

import java.util.List;
import java.util.Set;
import labjudge.model.SimilarityDocument;

public interface SimilarityStrategy {
    Set<List<?>> signature(SimilarityDocument document);
    double compare(Set<List<?>> left, Set<List<?>> right);
}
