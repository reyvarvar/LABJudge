package labjudge;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;

final class Similarity {
    private static final Pattern TOKEN = Pattern.compile(
            "/\\*[\\s\\S]*?\\*/|//[^\\r\\n]*|\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|"
            + "\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*|\\d[\\w.]*|[^\\s]");
    private static final Set<String> KEYWORDS = Set.of(("abstract assert boolean break byte case catch char class "
            + "const continue default do double else enum extends final finally float for goto if implements "
            + "import instanceof int interface long native new package private protected public return short "
            + "static strictfp super switch synchronized this throw throws transient try void volatile while "
            + "true false null record sealed permits var yield").split(" "));

    record Document(String label, String code, List<?> structure, String submission) {
        Document(String label, String code, List<?> structure) { this(label, code, structure, ""); }
    }
    record Match(Document left, Document right, boolean exact, double tokens, double structure) {
        double score() { return exact ? 1 : Math.max(tokens, structure); }
    }
    interface SimilarityStrategy { double compare(Set<?> left, Set<?> right); }
    abstract static class AbstractSimilarityStrategy implements SimilarityStrategy {
        @Override public double compare(Set<?> left, Set<?> right) {
            if (left.isEmpty() || right.isEmpty()) return 0;
            long intersection = left.stream().filter(right::contains).count();
            return (double) intersection / (left.size() + right.size() - intersection);
        }
    }
    static final class Jaccard extends AbstractSimilarityStrategy {}
    private record Signature(Document document, String digest, Set<List<String>> tokens, Set<List<?>> structure) {}

    static List<Match> compare(List<Document> documents, List<Document> starter, double threshold) {
        return compare(documents, starter, threshold, false);
    }

    static List<Match> compare(List<Document> documents, List<Document> starter, double threshold,
                               boolean acrossSubmissions) {
        var ignoredTokens = new HashSet<List<String>>();
        var ignoredDigests = new HashSet<String>();
        var ignoredStructure = new HashSet<List<?>>();
        for (Document document : starter) {
            ignoredDigests.add(digest(document.code()));
            ignoredTokens.addAll(grams(tokens(document.code()), 5));
            ignoredStructure.addAll(grams(document.structure(), 4));
        }
        var signatures = new ArrayList<Signature>();
        for (Document document : documents) {
            String digest = digest(document.code());
            if (ignoredDigests.contains(digest) || document.code().isBlank()) continue;
            Set<List<String>> words = grams(tokens(document.code()), 5);
            words.removeAll(ignoredTokens);
            var shape = new HashSet<List<?>>(grams(document.structure(), 4));
            shape.removeAll(ignoredStructure);
            signatures.add(new Signature(document, digest, words, shape));
        }
        SimilarityStrategy strategy = new Jaccard();
        var matches = new ArrayList<Match>();
        for (int i = 0; i < signatures.size(); i++) {
            for (int j = i + 1; j < signatures.size(); j++) {
                Signature a = signatures.get(i), b = signatures.get(j);
                if (acrossSubmissions && a.document().submission().equals(b.document().submission())) continue;
                var match = new Match(a.document(), b.document(), a.digest().equals(b.digest()),
                        strategy.compare(a.tokens(), b.tokens()), strategy.compare(a.structure(), b.structure()));
                if (match.score() >= threshold) matches.add(match);
            }
        }
        matches.sort(Comparator.comparingDouble(Match::score).reversed());
        return matches;
    }

    private static List<String> tokens(String code) {
        var matcher = TOKEN.matcher(code);
        var tokens = new ArrayList<String>();
        while (matcher.find()) {
            String token = matcher.group();
            if (token.startsWith("//") || token.startsWith("/*")) continue;
            if (Character.isJavaIdentifierStart(token.codePointAt(0)) && !KEYWORDS.contains(token)) token = "$id";
            tokens.add(token);
        }
        return tokens;
    }

    private static <T> Set<List<T>> grams(List<T> tokens, int size) {
        var result = new HashSet<List<T>>();
        if (tokens.isEmpty()) return result;
        size = Math.min(size, tokens.size());
        for (int i = 0; i <= tokens.size() - size; i++) result.add(List.copyOf(tokens.subList(i, i + size)));
        return result;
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
