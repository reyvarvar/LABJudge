package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import labjudge.model.AnalysisSnapshot;
import labjudge.monitor.AnalysisHistoryStore;
import static labjudge.ui.theme.SwingComponents.*;

public final class HistoryPanel extends JPanel {
    public static final String TITLE = "History";
    private final WorkspaceSession session;
    private final JTextArea historyView = text();
    private final AnalysisHistoryStore history = new AnalysisHistoryStore(
            Path.of(System.getProperty("labjudge.dataDir",
                    Path.of(System.getProperty("user.home"), ".labjudge").toString()), "history.tsv"));

    HistoryPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        add(page(bar(button("Refresh", this::readHistory)), scroll(historyView)), BorderLayout.CENTER);
    }

    void recordHistory() {
        try { history.append(session.project().location().toString(), session.overview().gauge().score(), session.analysis().findings().size()); }
        catch (IOException ex) { session.error(ex); }
    }

    void readHistory() {
        try {
            var rows = history.read();
            var out = new StringBuilder(rows.isEmpty() ? "No analyses recorded." : "");
            var previous = new HashMap<String, AnalysisSnapshot>();
            for (int i = rows.size() - 1; i >= 0; i--) {
                var row = rows.get(i);
                var prior = previous.put(row.project(), row);
                out.insert(0, row.time() + "  " + row.project() + "  |  " + row.score() + "/100  |  "
                        + row.findings() + " findings" + (prior == null ? "" : String.format(
                        "  |  %+.0f score, %+.0f findings", (double) row.score() - prior.score(),
                        (double) row.findings() - prior.findings())) + "\n");
            }
            historyView.setText(out.toString());
            historyView.setCaretPosition(0);
        } catch (IOException ex) { session.error(ex); }
    }
}
