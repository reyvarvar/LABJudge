package labjudge.exception;

import java.io.IOException;

public final class ReportExportException extends IOException {
    public ReportExportException(IOException cause) { super(cause); }
}
