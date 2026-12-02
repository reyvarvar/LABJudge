package labjudge.report;

import java.util.List;

public final class TextReportExporter extends AbstractReportExporter {
    @Override String render(List<List<String>> rows) {
        return String.join("\n", rows.stream().map(row -> String.join(" | ", row)).toList()) + "\n";
    }
}
