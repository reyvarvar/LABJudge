package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import labjudge.grader.BatchGradingService;
import labjudge.model.Rubric;
import labjudge.model.SubmissionGrade;
import labjudge.report.CsvReportExporter;
import static labjudge.ui.theme.SwingComponents.*;

public final class BatchGradingPanel extends JPanel {
    public static final String TITLE = "Batch Grading";
    private final WorkspaceSession session;
    private final JTable batchTable = table("Submission", "Functional", "Quality", "OOP", "Reliability",
            "Rubric score", "Override", "Note", "Diagnostics");
    private final javax.swing.table.TableRowSorter<DefaultTableModel> batchSorter =
            new javax.swing.table.TableRowSorter<>(model(batchTable));
    private List<SubmissionGrade> batch = List.of();
    private List<Path> submissions = List.of();
    private Rubric rubric = new Rubric(50, 20, 20, 10);

    BatchGradingPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        batchTable.setRowSorter(batchSorter);
        for (int column = 1; column <= 6; column++) {
            batchSorter.setComparator(column, Comparator.comparingDouble(BatchGradingPanel::sortableScore));
        }
        var batchFilter = new JTextField(12);
        batchFilter.addActionListener(event -> batchSorter.setRowFilter(batchFilter.getText().isBlank() ? null
                : RowFilter.regexFilter("(?i)" + Pattern.quote(batchFilter.getText().strip()), 0, 7, 8)));
        add(page(bar(button("Select submissions", this::chooseSubmissions), button("Rubric", this::editRubric),
                button("Grade batch", this::gradeBatch), button("Cancel", session::cancel),
                button("Batch CSV", () -> session.reports().export(new CsvReportExporter(), "csv", true)),
                new JLabel("Filter + Enter"), batchFilter), scroll(batchTable)), BorderLayout.CENTER);
    }

    private void chooseSubmissions() {
        var chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        chooser.setMultiSelectionEnabled(true);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        submissions = Arrays.stream(chooser.getSelectedFiles()).map(java.io.File::toPath).distinct().toList();
        session.status(submissions.size() + " submissions selected.");
    }

    private void editRubric() {
        var inputs = new LinkedHashMap<String, JTextField>();
        inputs.put("Functional correctness", new JTextField(Integer.toString(rubric.functional())));
        inputs.put("Code quality", new JTextField(Integer.toString(rubric.quality())));
        inputs.put("OOP", new JTextField(Integer.toString(rubric.oop())));
        inputs.put("Reliability", new JTextField(Integer.toString(rubric.reliability())));
        if (!session.confirmForm("Batch rubric", inputs)) return;
        try {
            int[] values = parseWeights(inputs);
            rubric = new Rubric(values[0], values[1], values[2], values[3]);
        } catch (IllegalArgumentException ex) { session.error(ex); }
    }

    private void gradeBatch() {
        if (submissions.isEmpty()) { session.status("Select submissions first."); return; }
        var paths = submissions;
        var cases = List.copyOf(session.grader().testCases());
        String main = session.grader().mainClass();
        var selectedRubric = rubric;
        var selectedWeights = Map.copyOf(session.overview().weights());
        var selectedTopics = Set.copyOf(session.oop().topics());
        boolean execute = !cases.isEmpty() && session.grader().approveExecution();
        session.work("Grading submissions", () -> BatchGradingService.grade(paths, main, cases, execute, selectedRubric,
                selectedWeights, selectedTopics, (count, total) ->
                        SwingUtilities.invokeLater(() -> session.status("Graded " + count + " / " + total))),
                rows -> {
                    batch = rows;
                    model(batchTable).setRowCount(0);
                    for (var row : rows) model(batchTable).addRow(new Object[]{row.submission().toString(),
                            display(row.functional()), row.quality(), row.oop(), row.reliability(),
                            display(row.score()), "", "", row.details()});
                });
    }

    private static double sortableScore(Object value) {
        try { return Double.parseDouble(Objects.toString(value, "")); }
        catch (NumberFormatException ex) { return -1; }
    }

    private static String display(Double number) {
        return number == null ? "NOT EVALUATED" : String.format(Locale.ROOT, "%.1f", number);
    }

    List<SubmissionGrade> grades() { return batch; }
    JTable gradeTable() { return batchTable; }
}
