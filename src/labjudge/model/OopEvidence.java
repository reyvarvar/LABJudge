package labjudge.model;

public record OopEvidence(String topic, EvidenceStatus status, String owner, String file, long line,
                String snippet, String explanation) {}
