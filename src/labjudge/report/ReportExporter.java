package labjudge.report;

import java.nio.file.Path;
import java.util.List;
import labjudge.exception.ReportExportException;

public interface ReportExporter { void export(Path file, List<List<String>> rows) throws ReportExportException; }
