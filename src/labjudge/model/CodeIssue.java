package labjudge.model;

public record CodeIssue(String rule, Severity severity, QualityCategory category, String file, long line,
               String message, String recommendation) {}
