package labjudge.exception;

import java.io.IOException;

public final class ExecutionTimeoutException extends IOException {
    public ExecutionTimeoutException(long timeoutMs) { super("Execution exceeded " + timeoutMs + " ms"); }
}
