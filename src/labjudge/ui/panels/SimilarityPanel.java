package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.nio.file.Path;
import java.util.List;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.SpinnerNumberModel;
import labjudge.analyzer.QualityAnalyzer;
import labjudge.grader.BatchGradingService;
import labjudge.model.Project;
import labjudge.model.SimilarityDocument;
import labjudge.model.SimilarityMatch;
import labjudge.similarity.SimilarityAnalyzer;
import labjudge.ui.charts.SimilarityHeatmapPanel;
import labjudge.ui.theme.AppTheme;
import static labjudge.ui.theme.SwingComponents.*;

public final class SimilarityPanel extends JPanel {
    public static final String TITLE = "Similarity";
    private final WorkspaceSession session;
    private final SimilarityHeatmapPanel heatmap = new SimilarityHeatmapPanel();
    private final JTable matches = table("File A", "File B", "SHA-256", "Token", "AST", "Review");
    private final JSpinner threshold = new JSpinner(new SpinnerNumberModel(70, 1, 100, 5));
    private List<SimilarityMatch> displayedMatches = List.of();
    private List<SimilarityDocument> starter = List.of();

    SimilarityPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        var similarityBody = page(heatmap, scroll(matches));
        add(page(bar(new JLabel("Threshold %"), threshold, button("Compare project", () -> compare(false)),
                button("Compare batch", () -> compare(true)), button("Exclude starter code", this::chooseStarter),
                button("Clear starter", () -> { starter = List.of(); session.status("Starter exclusion cleared."); }),
                button("Open pair", this::showPair)), similarityBody), BorderLayout.CENTER);
    }

    private void chooseStarter() {
        Path path = session.choosePath(false, JFileChooser.FILES_AND_DIRECTORIES);
        if (path == null) return;
        session.work("Reading starter code", () -> {
            Project template = Project.load(path);
            return BatchGradingService.documents(template, new QualityAnalyzer().analyze(template), "");
        }, documents -> starter = documents);
    }

    private void compare(boolean across) {
        if (across && session.batch().grades().isEmpty()) { session.status("Grade a batch first."); return; }
        if (!across && !session.hasProject()) return;
        var documents = across ? session.batch().grades().stream().flatMap(row -> row.documents().stream()).toList()
                : BatchGradingService.documents(session.project(), session.analysis(), "");
        var excluded = starter;
        double minimum = (Integer) threshold.getValue() / 100.0;
        session.work("Comparing Java sources", () -> SimilarityAnalyzer.compare(documents, excluded, minimum, across), values -> {
            displayedMatches = values;
            heatmap.setMatches(values);
            model(matches).setRowCount(0);
            for (var match : values) model(matches).addRow(new Object[]{match.left().label(), match.right().label(),
                    match.exact() ? "Exact" : "—", percent(match.tokens()), percent(match.structure()), "NEEDS REVIEW"});
        });
    }

    private void showPair() {
        if (matches.getSelectedRow() < 0) return;
        var match = displayedMatches.get(matches.convertRowIndexToModel(matches.getSelectedRow()));
        var left = text();
        left.setText(match.left().code());
        var right = text();
        right.setText(match.right().code());
        var panel = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                page(new JLabel(match.left().label()), scroll(left)),
                page(new JLabel(match.right().label()), scroll(right)));
        AppTheme.styleSplit(panel);
        panel.setPreferredSize(new Dimension(850, 440));
        panel.setResizeWeight(.5);
        JOptionPane.showMessageDialog(this, panel, "Similarity review", JOptionPane.PLAIN_MESSAGE);
    }

    private static String percent(double value) { return Math.round(value * 100) + "%"; }
}
