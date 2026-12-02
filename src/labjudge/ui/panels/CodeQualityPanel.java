package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Objects;
import javax.swing.JPanel;
import javax.swing.JTable;
import static labjudge.ui.theme.SwingComponents.*;

public final class CodeQualityPanel extends JPanel {
    public static final String TITLE = "Code Quality";
    private final WorkspaceSession session;
    private final JTable findings = table("Severity", "Rule", "File", "Line", "Finding", "Recommendation");
    private final JTable metrics = table("Class", "Method", "Complexity", "Lines", "Parameters", "Nesting");

    CodeQualityPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        findings.getSelectionModel().addListSelectionListener(event -> {
            int selected = findings.getSelectedRow();
            if (!event.getValueIsAdjusting() && selected >= 0) {
                int row = findings.convertRowIndexToModel(selected);
                session.source().showSource(Objects.toString(model(findings).getValueAt(row, 2)),
                        ((Number) model(findings).getValueAt(row, 3)).longValue());
            }
        });
        findings.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) openFinding();
            }
        });
        add(page(bar(button("Open finding", this::openFinding)),
                split(scroll(findings), scroll(metrics))), BorderLayout.CENTER);
    }

    private void openFinding() {
        int selected = findings.getSelectedRow();
        if (selected < 0) return;
        int row = findings.convertRowIndexToModel(selected);
        session.openSource(Objects.toString(model(findings).getValueAt(row, 2)),
                ((Number) model(findings).getValueAt(row, 3)).longValue());
    }

    void renderFindings() {
        model(findings).setRowCount(0);
        for (var f : session.analysis().findings()) model(findings).addRow(new Object[]{
                f.severity(), f.rule(), f.file(), f.line(), f.message(), f.recommendation()});
        model(metrics).setRowCount(0);
        for (var m : session.analysis().metrics()) model(metrics).addRow(new Object[]{
                m.owner(), m.method(), m.complexity(), m.lines(), m.parameters(), m.nesting()});
    }
}
