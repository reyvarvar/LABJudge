package labjudge.exception;

import java.io.IOException;

public final class SourceParsingException extends IOException {
    public SourceParsingException(IOException cause) { super("Unable to read Java syntax", cause); }
}
