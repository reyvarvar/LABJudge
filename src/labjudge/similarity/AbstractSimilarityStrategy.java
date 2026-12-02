package labjudge.similarity;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public abstract class AbstractSimilarityStrategy implements SimilarityStrategy {
    @Override public final double compare(Set<List<?>> left, Set<List<?>> right) {
        if (left.isEmpty() || right.isEmpty()) return 0;
        long intersection = left.stream().filter(right::contains).count();
        return (double) intersection / (left.size() + right.size() - intersection);
    }

    protected final Set<List<?>> grams(List<?> sequence, int window) {
        var result = new HashSet<List<?>>();
        if (sequence.isEmpty()) return result;
        int size = Math.min(window, sequence.size());
        for (int i = 0; i <= sequence.size() - size; i++) {
            result.add(List.copyOf(sequence.subList(i, i + size)));
        }
        return result;
    }
}
