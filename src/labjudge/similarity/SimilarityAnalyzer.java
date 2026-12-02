package labjudge.similarity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import labjudge.model.SimilarityDocument;
import labjudge.model.SimilarityMatch;

public final class SimilarityAnalyzer {
    private record Signature(SimilarityDocument document, String digest, Set<List<?>> tokens, Set<List<?>> structure) {}

    public static List<SimilarityMatch> compare(List<SimilarityDocument> documents, List<SimilarityDocument> starter, double threshold) {
        return compare(documents, starter, threshold, false);
    }

    public static List<SimilarityMatch> compare(List<SimilarityDocument> documents, List<SimilarityDocument> starter, double threshold,
                               boolean acrossSubmissions) {
        SimilarityStrategy tokenStrategy = new TokenSimilarityStrategy();
        SimilarityStrategy structureStrategy = new StructuralSimilarityStrategy();
        var ignoredTokens = new HashSet<List<?>>();
        var ignoredDigests = new HashSet<String>();
        var ignoredStructure = new HashSet<List<?>>();
        for (SimilarityDocument document : starter) {
            ignoredDigests.add(digest(document.code()));
            ignoredTokens.addAll(tokenStrategy.signature(document));
            ignoredStructure.addAll(structureStrategy.signature(document));
        }
        var signatures = new ArrayList<Signature>();
        for (SimilarityDocument document : documents) {
            String digest = digest(document.code());
            if (ignoredDigests.contains(digest) || document.code().isBlank()) continue;
            Set<List<?>> words = tokenStrategy.signature(document);
            words.removeAll(ignoredTokens);
            var shape = structureStrategy.signature(document);
            shape.removeAll(ignoredStructure);
            signatures.add(new Signature(document, digest, words, shape));
        }
        var matches = new ArrayList<SimilarityMatch>();
        for (int i = 0; i < signatures.size(); i++) {
            for (int j = i + 1; j < signatures.size(); j++) {
                Signature a = signatures.get(i), b = signatures.get(j);
                if (acrossSubmissions && a.document().submission().equals(b.document().submission())) continue;
                var match = new SimilarityMatch(a.document(), b.document(), a.digest().equals(b.digest()),
                        tokenStrategy.compare(a.tokens(), b.tokens()), structureStrategy.compare(a.structure(), b.structure()));
                if (match.score() >= threshold) matches.add(match);
            }
        }
        matches.sort(Comparator.comparingDouble(SimilarityMatch::score).reversed());
        return matches;
    }

    private static String digest(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new AssertionError(ex);
        }
    }
}
