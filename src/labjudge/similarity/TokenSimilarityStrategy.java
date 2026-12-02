package labjudge.similarity;

import java.util.List;
import java.util.Set;
import labjudge.model.SimilarityDocument;

public final class TokenSimilarityStrategy extends AbstractSimilarityStrategy {
    @Override public Set<List<?>> signature(SimilarityDocument document) {
        return grams(JavaTokenizer.tokens(document.code()), 5);
    }
}
