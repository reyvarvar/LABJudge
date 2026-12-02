package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import labjudge.model.AnalysisResult;
import labjudge.model.CodeIssue;
import labjudge.model.QualityCategory;
import labjudge.ui.charts.BarChartPanel;
import labjudge.ui.charts.ScoreGaugePanel;
import static labjudge.ui.theme.SwingComponents.*;

public final class OverviewPanel extends JPanel {
    public static final String TITLE = "Overview";
    private final WorkspaceSession session;
    private final ScoreGaugePanel gauge = new ScoreGaugePanel();
    private final JTextArea overview = text();
    private final Map<QualityCategory, Integer> weights = new EnumMap<>(AnalysisResult.WEIGHTS);

    OverviewPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        overview.setText("Import a project to see its quality score and findings.");
        add(page(bar(button("Quality weights", this::editWeights),
                button("Export score chart", () -> session.reports().exportPng(gauge))), details()), BorderLayout.CENTER);
    }

    void renderScore() {
        if (session.analysis() == null) return;
        int score = session.analysis().score(session.compiled(), weights);
        var scores = session.analysis().scores(session.compiled());
        gauge.setScore(score);
        breakdown.setScores(scores);
        String rating = score >= 90 ? "Excellent" : score >= 80 ? "Good" : score >= 70 ? "Fair"
                : score >= 60 ? "Needs Improvement" : "Critical";
        var out = new StringBuilder(score + "/100   " + rating + "\n"
                + session.project().sources().size() + " source files · " + session.analysis().findings().size() + " findings\n\n");
        for (var category : QualityCategory.values()) out.append(category).append("  ")
                .append(scores.containsKey(category) ? scores.get(category) + "/100" : "NOT EVALUATED")
                .append("  (").append(weights.get(category)).append("%)\n");
        out.append("\nFiles with most findings\n");
        session.analysis().findings().stream().collect(java.util.stream.Collectors.groupingBy(CodeIssue::file,
                TreeMap::new, java.util.stream.Collectors.counting())).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(10)
                .forEach(e -> out.append(e.getKey()).append("  ").append(e.getValue()).append('\n'));
        out.append("\nFinding deductions before category floor\n");
        session.analysis().findings().stream().filter(f -> AnalysisResult.deduction(f.severity()) > 0).forEach(f ->
                out.append('-').append(AnalysisResult.deduction(f.severity())).append("  ").append(f.rule())
                        .append("  ").append(f.file()).append(':').append(f.line()).append('\n'));
        overview.setText(out.toString());
        overview.setCaretPosition(0);
    }

    private void editWeights() {
        var inputs = new LinkedHashMap<String, JTextField>();
        for (var category : QualityCategory.values()) inputs.put(category.toString(),
                new JTextField(weights.get(category).toString()));
        if (!session.confirmForm("Quality weights", inputs)) return;
        try {
            int[] values = parseWeights(inputs);
            int i = 0;
            for (var category : QualityCategory.values()) weights.put(category, values[i++]);
            renderScore();
        } catch (IllegalArgumentException ex) { session.error(ex); }
    }

    private final BarChartPanel breakdown = new BarChartPanel();

    ScoreGaugePanel gauge() { return gauge; }
    Map<QualityCategory, Integer> categoryScores() { return breakdown.scores(); }
    Map<QualityCategory, Integer> weights() { return Map.copyOf(weights); }

    private JPanel details() {
        var details = new JPanel(new BorderLayout(0, 14));
        details.setOpaque(false);
        details.add(summaryCards(), BorderLayout.NORTH);
        details.add(card("Analysis details", scroll(overview)));
        return details;
    }

    private JPanel summaryCards() {
        var row = new JPanel(new GridLayout(1, 2, 16, 0));
        row.setOpaque(false);
        row.add(card("Project quality", gauge));
        row.add(card("Quality breakdown", breakdown));
        return row;
    }
}
