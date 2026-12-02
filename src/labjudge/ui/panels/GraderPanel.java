package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import labjudge.grader.AutomatedGrader;
import labjudge.model.OutputComparison;
import labjudge.model.Project;
import labjudge.model.TestCase;
import static labjudge.ui.theme.SwingComponents.*;

public final class GraderPanel extends JPanel {
    public static final String TITLE = "Compiler & Testing";
    private final WorkspaceSession session;
    private final JTextArea diagnostics = text();
    private final JTable tests = table("Name", "Timeout (ms)", "Weight", "Comparison");
    private final JTable outcomes = table("Test", "Status", "Output", "Error");
    private final JTextField mainClass = new JTextField("Main", 20);
    private final List<TestCase> testCases = new ArrayList<>();

    GraderPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        var compilationResults = split(scroll(diagnostics), scroll(outcomes));
        add(page(bar(new JLabel("Main class"), mainClass, button("Add test", () -> editTest(-1)),
                button("Edit", () -> { if (selectedTest() >= 0) editTest(selectedTest()); }), button("Remove", this::removeTest),
                button("Compile", () -> grade(false)), button("Run tests", () -> grade(true)),
                button("Cancel", session::cancel)), split(scroll(tests), compilationResults)), BorderLayout.CENTER);
    }

    private int selectedTest() {
        int index = tests.getSelectedRow();
        return index < 0 ? -1 : tests.convertRowIndexToModel(index);
    }

    private void editTest(int index) {
        var previous = index < 0 ? new TestCase("Test " + (testCases.size() + 1), "", "",
                2000, 1, OutputComparison.NORMALIZED_WHITESPACE) : testCases.get(index);
        var name = new JTextField(previous.name());
        var input = new JTextArea(previous.input(), 4, 30);
        var output = new JTextArea(previous.output(), 4, 30);
        var timeout = new JTextField(Long.toString(previous.timeoutMs()));
        var weight = new JTextField(Integer.toString(previous.weight()));
        var comparison = new JComboBox<>(OutputComparison.values());
        comparison.setSelectedItem(previous.comparison());
        var form = new LinkedHashMap<String, JComponent>();
        form.put("Name", name);
        form.put("Standard input", scroll(input));
        form.put("Expected output", scroll(output));
        form.put("Timeout (ms)", timeout);
        form.put("Weight", weight);
        form.put("Comparison", comparison);
        if (!session.confirmForm("Test case", form)) return;
        try {
            var test = new TestCase(name.getText(), input.getText(), output.getText(),
                    Long.parseLong(timeout.getText()), Integer.parseInt(weight.getText()),
                    (OutputComparison) comparison.getSelectedItem());
            if (index < 0) testCases.add(test);
            else testCases.set(index, test);
            refreshTests();
        } catch (IllegalArgumentException ex) { session.error(ex); }
    }

    private void removeTest() {
        int row = selectedTest();
        if (row >= 0) { testCases.remove(row); refreshTests(); }
    }

    private void refreshTests() {
        model(tests).setRowCount(0);
        for (var test : testCases) model(tests).addRow(new Object[]{
                test.name(), test.timeoutMs(), test.weight(), test.comparison()});
    }

    boolean approveExecution() {
        return JOptionPane.showConfirmDialog(this,
                "Run only programs you trust. ProcessBuilder is not a security sandbox.\n"
                + "The program can access files and resources available to this account.\nContinue?",
                "Confirm program execution", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private void grade(boolean execute) {
        if (!session.hasProject()) return;
        var cases = List.copyOf(testCases);
        if (execute && cases.isEmpty()) { session.status("Add a test case first."); return; }
        if (execute && !approveExecution()) return;
        Project selected = session.project();
        String main = mainClass.getText().strip();
        session.work(execute ? "Running test cases" : "Compiling Java sources", () -> AutomatedGrader.grade(selected, main, cases, execute),
                result -> {
                    session.setCompiled(result.compilation().success());
                    diagnostics.setText((session.compiled() ? "Compilation successful" : "Compilation failed") + "\n"
                            + String.join("\n", result.compilation().diagnostics()));
                    model(outcomes).setRowCount(0);
                    for (var outcome : result.outcomes()) model(outcomes).addRow(new Object[]{
                            outcome.name(), outcome.status().toString().replace('_', ' '), outcome.stdout(), outcome.stderr()});
                    session.overview().renderScore();
                    session.history().recordHistory();
                });
    }

    void clearResults() {
        diagnostics.setText("");
        model(outcomes).setRowCount(0);
    }

    List<TestCase> testCases() { return List.copyOf(testCases); }
    String mainClass() { return mainClass.getText().strip(); }
}
