package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import labjudge.model.QualityCategory;
import labjudge.report.CsvReportExporter;
import labjudge.report.HtmlReportExporter;
import labjudge.report.PngExporter;
import labjudge.report.ReportExporter;
import labjudge.report.TextReportExporter;
import static labjudge.ui.theme.SwingComponents.*;

public final class ReportsPanel extends JPanel {
    public static final String TITLE = "Reports";
    private final WorkspaceSession session;

    ReportsPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        add(page(bar(button("Project CSV", () -> export(new CsvReportExporter(), "csv", false)),
                button("Project TXT", () -> export(new TextReportExporter(), "txt", false)),
                button("Project HTML", () -> export(new HtmlReportExporter(), "html", false)),
                button("UML PNG", () -> exportPng(session.uml().canvas()))), new JLabel("Project reports include scores and findings.")), BorderLayout.CENTER);
    }

    void export(ReportExporter exporter, String extension, boolean isBatch) {
        if (isBatch && session.batch().grades().isEmpty()) { session.status("Grade a batch first."); return; }
        if (!isBatch && !session.hasProject()) return;
        Path path = session.savePath(extension);
        if (path == null) return;
        var rows = new ArrayList<List<String>>();
        if (isBatch) {
            if (session.batch().gradeTable().isEditing() && !session.batch().gradeTable().getCellEditor().stopCellEditing()) return;
            rows.add(List.of("Submission", "Functional", "Quality", "OOP", "Reliability", "Rubric score",
                    "Override", "Final grade", "Note", "Diagnostics"));
            for (int modelRow = 0; modelRow < model(session.batch().gradeTable()).getRowCount(); modelRow++) {
                var row = new ArrayList<String>();
                for (int j = 0; j < session.batch().gradeTable().getColumnCount(); j++)
                    row.add(Objects.toString(model(session.batch().gradeTable()).getValueAt(modelRow, j), ""));
                row.add(7, row.get(6).isBlank() ? row.get(5) : row.get(6));
                rows.add(row);
            }
        } else {
            rows.add(List.of("Item", "Value", "File", "Line", "Details"));
            rows.add(List.of("Project", session.project().location().toString()));
            rows.add(List.of("Score", Integer.toString(session.overview().gauge().score())));
            for (var category : QualityCategory.values()) rows.add(List.of(category.toString(),
                    Objects.toString(session.overview().categoryScores().get(category), "NOT EVALUATED")));
            for (var finding : session.analysis().findings()) rows.add(List.of(finding.rule(), finding.severity().toString(),
                    finding.file(), Long.toString(finding.line()), finding.message() + " " + finding.recommendation()));
        }
        session.work("Exporting report", () -> { exporter.export(path, rows); return path; },
                file -> session.status("Saved " + file));
    }

    void exportPng(JComponent component) {
        if (!session.hasProject()) return;
        if (component.getWidth() <= 0 || component.getHeight() <= 0) {
            session.navigate(component == session.uml().canvas() ? UmlPanel.TITLE : OverviewPanel.TITLE);

        }
        Path path = session.savePath("png");
        if (path == null) return;
        try { PngExporter.export(component, path); session.status("Saved " + path); }
        catch (IOException ex) { session.error(ex); }
    }
}
