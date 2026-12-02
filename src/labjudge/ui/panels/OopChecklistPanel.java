package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.AbstractButton;
import javax.swing.JCheckBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import labjudge.analyzer.OopComplianceAnalyzer;
import labjudge.model.EvidenceStatus;
import labjudge.model.OopEvidence;
import static labjudge.ui.theme.SwingComponents.*;

public final class OopChecklistPanel extends JPanel {
    public static final String TITLE = "OOP Checklist";
    private final WorkspaceSession session;
    private final JTextArea checklist = text();
    private final Set<String> topics = new LinkedHashSet<>(OopComplianceAnalyzer.TOPICS);

    OopChecklistPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        add(page(bar(button("Customize checklist", this::editChecklist)), scroll(checklist)), BorderLayout.CENTER);
    }

    void renderChecklist() {
        var out = new StringBuilder();
        for (String topic : topics) {
            var evidence = session.analysis() == null ? List.<OopEvidence>of() : session.analysis().evidence().stream()
                    .filter(e -> e.topic().equals(topic)).toList();
            var best = evidence.stream().map(OopEvidence::status).min(Comparator.comparingInt(s -> switch (s) {
                case DETECTED -> 0; case PARTIALLY_DETECTED -> 1; case NEEDS_MANUAL_REVIEW -> 2; case NOT_DETECTED -> 3;
            })).orElse(EvidenceStatus.NOT_DETECTED);
            out.append(topic).append("  ·  ").append(best.toString().replace('_', ' ')).append('\n');
            for (var item : evidence) out.append("  ").append(item.owner()).append("  ").append(item.file())
                    .append(':').append(item.line()).append("  ").append(item.explanation())
                    .append("\n    ").append(item.snippet()).append('\n');
            out.append('\n');
        }
        checklist.setText(out.toString());
        checklist.setCaretPosition(0);
    }

    private void editChecklist() {
        var panel = new JPanel(new GridLayout(0, 2, 6, 6));
        var checks = OopComplianceAnalyzer.TOPICS.stream().map(topic -> new JCheckBox(topic, topics.contains(topic))).toList();
        checks.forEach(panel::add);
        if (JOptionPane.showConfirmDialog(this, panel, "PBO checklist", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            topics.clear();
            checks.stream().filter(AbstractButton::isSelected).map(AbstractButton::getText).forEach(topics::add);
            renderChecklist();
        }
    }

    Set<String> topics() { return Set.copyOf(topics); }
}
