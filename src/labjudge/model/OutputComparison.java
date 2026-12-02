package labjudge.model;

import labjudge.grader.OutputComparator;

public enum OutputComparison implements OutputComparator {
    EXACT, IGNORE_TRAILING_WHITESPACE, NORMALIZED_WHITESPACE;
    @Override public boolean matches(String actual, String expected) {
        return normalize(actual).equals(normalize(expected));
    }
    private String normalize(String value) {
        return switch (this) {
            case EXACT -> value;
            case IGNORE_TRAILING_WHITESPACE -> value.replace("\r\n", "\n")
                    .replaceAll("(?m)[ \\t]+$", "").stripTrailing();
            case NORMALIZED_WHITESPACE -> value.strip().replaceAll("\\s+", " ");
        };
    }
}
