package labjudge.model;

import java.util.List;

public record CompilationResult(boolean success, List<String> diagnostics) {}
