package labjudge.exception;

import java.nio.file.Path;

public final class InvalidSubmissionException extends java.io.IOException {
    public InvalidSubmissionException(Path path, Throwable cause) {
        super("Unable to read submission " + path + ": " + cause.getMessage(), cause);
    }
}
