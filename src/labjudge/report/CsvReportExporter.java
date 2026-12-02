package labjudge.report;

import java.util.List;

public final class CsvReportExporter extends AbstractReportExporter {
    @Override String render(List<List<String>> rows) {
        return String.join("\r\n", rows.stream().map(row ->
                String.join(",", row.stream().map(CsvReportExporter::csv).toList())).toList()) + "\r\n";
    }

    private static String csv(String value) {
        String stripped = value.stripLeading();
        if (value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n")
                || (!stripped.isEmpty() && "=+-@＝＋－＠".indexOf(stripped.charAt(0)) >= 0))
            value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
