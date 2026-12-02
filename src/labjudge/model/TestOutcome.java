package labjudge.model;

public record TestOutcome(String name, GradingStatus status, String stdout, String stderr, int weight) {}
