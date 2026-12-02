package labjudge.model;

public record TestCase(String name, String input, String output, long timeoutMs, int weight, OutputComparison comparison) {
    public TestCase {
        if (name.isBlank() || timeoutMs < 1 || timeoutMs > 120_000 || weight < 1 || weight > 100)
            throw new IllegalArgumentException("Use a name, timeout between 1 and 120000 ms, and weight 1–100.");
    }
}
