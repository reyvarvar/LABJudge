package labjudge.model;

public record SimilarityMatch(SimilarityDocument left, SimilarityDocument right, boolean exact, double tokens, double structure) {
    public double score() { return exact ? 1 : Math.max(tokens, structure); }
}
