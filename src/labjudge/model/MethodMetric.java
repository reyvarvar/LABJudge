package labjudge.model;

public record MethodMetric(String owner, String method, int complexity, long lines, int parameters, int nesting) {}
