package labjudge;

import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

final class Reports {
    interface ReportExporter { void export(Path file, List<List<String>> rows) throws ReportExportException; }
    static final class ReportExportException extends IOException {
        ReportExportException(IOException cause) { super(cause); }
    }
    abstract static class AbstractReportExporter implements ReportExporter {
        abstract String render(List<List<String>> rows);
        @Override public void export(Path file, List<List<String>> rows) throws ReportExportException {
            try { Files.writeString(file, render(rows)); }
            catch (IOException ex) { throw new ReportExportException(ex); }
        }
    }
    static final class Csv extends AbstractReportExporter {
        @Override String render(List<List<String>> rows) {
            return String.join("\r\n", rows.stream().map(row ->
                    String.join(",", row.stream().map(Reports::csv).toList())).toList()) + "\r\n";
        }
    }
    static final class Text extends AbstractReportExporter {
        @Override String render(List<List<String>> rows) {
            return String.join("\n", rows.stream().map(row -> String.join(" | ", row)).toList()) + "\n";
        }
    }
    static final class Html extends AbstractReportExporter {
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
    }

    private static String csv(String value) {
        String stripped = value.stripLeading();
        if (value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n")
                || (!stripped.isEmpty() && "=+-@＝＋－＠".indexOf(stripped.charAt(0)) >= 0))
            value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static String html(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    record Snapshot(Instant time, String project, int score, int findings) {}
    static final class History {
        private final Path file;
        History(Path file) { this.file = file; }
        synchronized void append(String project, int score, int findings) throws IOException {
            Files.createDirectories(file.toAbsolutePath().getParent());
            String key = Base64.getUrlEncoder().encodeToString(project.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Files.writeString(file, Instant.now() + "\t" + key + "\t" + score + "\t" + findings + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        synchronized List<Snapshot> read() throws IOException {
            if (!Files.exists(file)) return List.of();
            var snapshots = new ArrayList<Snapshot>();
            try (var lines = Files.lines(file)) {
                lines.forEach(line -> {
                    try {
                        String[] parts = line.split("\t", -1);
                        if (parts.length == 4) snapshots.add(new Snapshot(Instant.parse(parts[0]),
                                new String(Base64.getUrlDecoder().decode(parts[1]), java.nio.charset.StandardCharsets.UTF_8),
                                Integer.parseInt(parts[2]), Integer.parseInt(parts[3])));
                    } catch (IllegalArgumentException | java.time.format.DateTimeParseException ignored) {
                        // Skip a damaged record and continue reading other snapshots.
                    }
                });
            }
            Collections.reverse(snapshots);
            return List.copyOf(snapshots);
        }
    }
}
