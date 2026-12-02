package labjudge.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import labjudge.exception.ReportExportException;

public abstract class AbstractReportExporter implements ReportExporter {
    abstract String render(List<List<String>> rows);
    @Override public void export(Path file, List<List<String>> rows) throws ReportExportException {
        try { Files.writeString(file, render(rows)); }
        catch (IOException ex) { throw new ReportExportException(ex); }
    }
}
