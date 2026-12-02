package labjudge.report;

import java.util.List;

public final class HtmlReportExporter extends AbstractReportExporter {
    @Override String render(List<List<String>> rows) {
        var out = new StringBuilder("<!doctype html><meta charset=\"utf-8\"><title>LabJudge report</title>"
                + "<style>body{font:16px system-ui;color:#e2e8f0;background:#0f172a;padding:2em}"
                + "td,th{padding:.6em;border:1px solid #475569;text-align:left}"
                + "table{border-collapse:collapse}</style><h1>LabJudge report</h1><table>");
        for (int i = 0; i < rows.size(); i++) {
            String cell = i == 0 ? "th" : "td";
            out.append("<tr>");
            for (String value : rows.get(i)) {
                out.append('<').append(cell).append('>').append(html(value)).append("</").append(cell).append('>');
            }
            out.append("</tr>");
        }
        return out.append("</table>").toString();
    }

    private static String html(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
