package labjudge;

import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.*;
import javax.swing.tree.*;

public final class LabJudge extends JFrame {
    private static final String[] PAGES = {"Overview", "Source Explorer", "Code Quality", "Similarity",
            "OOP Checklist", "Compiler & Testing", "UML & Dependencies", "Live Monitor", "History",
            "Reports", "Batch Grading"};
    private static final Pattern HIGHLIGHT = Pattern.compile(
            "//[^\\n]*|/\\*[\\s\\S]*?\\*/|\"(?:\\\\.|[^\"\\\\])*\"|"
            + "\\b(?:package|import|public|private|protected|static|final|class|interface|record|enum|abstract|"
            + "extends|implements|new|return|if|else|while|for|try|catch|throw|throws|int|void|boolean|null)\\b");
    private final JPanel cards = new JPanel(new CardLayout());
    private final DefaultListModel<String> navModel = new DefaultListModel<>();
    private final JList<String> navigation = new JList<>(navModel);
    private final JLabel projectName = new JLabel("No project selected");
    private final JLabel status = new JLabel("Open a Java file, project folder, or ZIP to begin.");
    private final JComboBox<String> mode = new JComboBox<>(new String[]{"Student", "Lecturer / Assistant"});
    private final Visuals.Gauge gauge = new Visuals.Gauge();
    private final Visuals.Heatmap heatmap = new Visuals.Heatmap();
    private final Visuals.Uml uml = new Visuals.Uml(type -> openSource(type.file(), type.line()));
    private final JTextArea overview = text();
    private final JTextArea checklist = text();
    private final JTextArea diagnostics = text();
    private final JTextArea historyView = text();
    private final JTextArea dependencyView = text();
    private final JTextPane editor = new JTextPane();
    private final JTextArea lineNumbers = text();
    private final JTree sourceTree = new JTree(new DefaultMutableTreeNode("Open a project"));
    private final JTable findings = table("Severity", "Rule", "File", "Line", "Finding", "Recommendation");
    private final JTable metrics = table("Class", "Method", "Complexity", "Lines", "Parameters", "Nesting");
    private final JTable matches = table("File A", "File B", "SHA-256", "Token", "AST", "Review");
    private final JTable tests = table("Name", "Timeout (ms)", "Weight", "Comparison");
    private final JTable outcomes = table("Test", "Status", "Output", "Error");
    private final JTable batchTable = table("Submission", "Functional", "Quality", "OOP", "Reliability",
            "Rubric score", "Override", "Note", "Diagnostics");
    private final javax.swing.table.TableRowSorter<DefaultTableModel> batchSorter =
            new javax.swing.table.TableRowSorter<>(model(batchTable));
    private final JTextField mainClass = new JTextField("Main", 20);
    private final JLabel monitorStatus = new JLabel("Monitoring stopped");
    private final JSpinner threshold = new JSpinner(new SpinnerNumberModel(70, 1, 100, 5));
    private final Reports.History history = new Reports.History(
            Path.of(System.getProperty("labjudge.dataDir",
                    Path.of(System.getProperty("user.home"), ".labjudge").toString()), "history.tsv"));
    private final List<Grader.TestCase> testCases = new ArrayList<>();
    private final Map<Analysis.Category, Integer> weights = new EnumMap<>(Analysis.WEIGHTS);
    private final Set<String> topics = new LinkedHashSet<>(Analysis.TOPICS);
    private List<Similarity.Match> displayedMatches = List.of();
    private List<Similarity.Document> starter = List.of();
    private List<Batch.Row> batch = List.of();
    private List<Path> submissions = List.of();
    private Batch.Rubric rubric = new Batch.Rubric(50, 20, 20, 10);
    private Project project;
    private Analysis.Result analysis;
    private Boolean compiled;
    private Monitor monitor;
    private SwingWorker<?, ?> active;
    private boolean rescanPending;

    private LabJudge() {
        super("LabJudge Pro");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(960, 610));
        var screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1240, screen.width), Math.min(775, Math.max(610, screen.height - 56)));
        setLocationRelativeTo(null);
        var shell = new JPanel(new BorderLayout(12, 12));
        shell.setBorder(new EmptyBorder(14, 14, 12, 14));
        var header = bar(new JLabel("LabJudge Pro"), button("Open project", this::chooseProject),
                projectName, new JLabel("Mode"), mode);
        shell.add(header, BorderLayout.NORTH);
        navigation.setFixedCellHeight(34);
        navigation.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        navigation.addListSelectionListener(event -> {
            String page = navigation.getSelectedValue();
            if (page == null || event.getValueIsAdjusting()) return;
            ((CardLayout) cards.getLayout()).show(cards, page);
            if (page.equals("History")) readHistory();
        });
        var sidebar = new JScrollPane(navigation);
        sidebar.setPreferredSize(new Dimension(190, 330));
        shell.add(sidebar, BorderLayout.WEST);
        shell.add(cards, BorderLayout.CENTER);
        shell.add(status, BorderLayout.SOUTH);
        setContentPane(shell);
        initPages();
        mode.addActionListener(event -> refreshNavigation());
        refreshNavigation();
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) {
                rescanPending = false;
                if (active != null) active.cancel(true);
                stopMonitor();
            }
        });
    }

    private void initPages() {
        cards.add(page(bar(button("Quality weights", this::editWeights),
                button("Export score chart", () -> exportPng(gauge))), split(gauge, scroll(overview))), PAGES[0]);
        editor.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        editor.setEditable(false);
        lineNumbers.setFont(editor.getFont());
        lineNumbers.setBackground(Visuals.PANEL);
        lineNumbers.setBorder(new EmptyBorder(3, 8, 0, 8));
        var codeScroll = scroll(editor);
        codeScroll.setRowHeaderView(lineNumbers);
        sourceTree.addTreeSelectionListener(event -> {
            Object item = sourceTree.getLastSelectedPathComponent();
            if (item instanceof DefaultMutableTreeNode node && node.getUserObject() instanceof SourceNode source)
                showSource(source.path(), 1);
        });
        var explorer = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, scroll(sourceTree), codeScroll);
        explorer.setDividerLocation(240);
        cards.add(explorer, PAGES[1]);
        findings.getSelectionModel().addListSelectionListener(event -> {
            int selected = findings.getSelectedRow();
            if (!event.getValueIsAdjusting() && selected >= 0) {
                int row = findings.convertRowIndexToModel(selected);
                showSource(Objects.toString(model(findings).getValueAt(row, 2)),
                        ((Number) model(findings).getValueAt(row, 3)).longValue());
            }
        });
        findings.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) openFinding();
            }
        });
        cards.add(page(bar(button("Open finding", this::openFinding)),
                split(scroll(findings), scroll(metrics))), PAGES[2]);
        var similarityBody = page(heatmap, scroll(matches));
        cards.add(page(bar(new JLabel("Threshold %"), threshold, button("Compare project", () -> compare(false)),
                button("Compare batch", () -> compare(true)), button("Exclude starter code", this::chooseStarter),
                button("Clear starter", () -> { starter = List.of(); status.setText("Starter exclusion cleared."); }),
                button("Open pair", this::showPair)), similarityBody), PAGES[3]);
        cards.add(page(bar(button("Customize checklist", this::editChecklist)), scroll(checklist)), PAGES[4]);
        var compilationResults = split(scroll(diagnostics), scroll(outcomes));
        cards.add(page(bar(new JLabel("Main class"), mainClass, button("Add test", () -> editTest(-1)),
                button("Edit", () -> { if (selectedTest() >= 0) editTest(selectedTest()); }), button("Remove", this::removeTest),
                button("Compile", () -> grade(false)), button("Run tests", () -> grade(true)),
                button("Cancel", this::cancel)), split(scroll(tests), compilationResults)), PAGES[5]);
        var filter = new JTextField(16);
        cards.add(page(bar(new JLabel("Package prefix"), filter, button("Filter", () -> uml.filter(filter.getText())),
                button("Auto layout / Reset", uml::reset), button("Export PNG", () -> exportPng(uml))),
                split(uml, scroll(dependencyView))), PAGES[6]);
        cards.add(page(bar(button("Start", this::startMonitor), button("Pause", () -> pauseMonitor(true)),
                button("Resume", () -> pauseMonitor(false)), button("Stop", this::stopMonitor),
                button("Rescan", () -> requestRescan(false))), monitorStatus), PAGES[7]);
        cards.add(page(bar(button("Refresh", this::readHistory)), scroll(historyView)), PAGES[8]);
        cards.add(page(bar(button("Project CSV", () -> export(new Reports.Csv(), "csv", false)),
                button("Project TXT", () -> export(new Reports.Text(), "txt", false)),
                button("Project HTML", () -> export(new Reports.Html(), "html", false)),
                button("UML PNG", () -> exportPng(uml))), new JLabel("Project reports include scores and findings.")), PAGES[9]);
        batchTable.setRowSorter(batchSorter);
        for (int column = 1; column <= 6; column++) {
            batchSorter.setComparator(column, Comparator.comparingDouble(LabJudge::sortableScore));
        }
        var batchFilter = new JTextField(12);
        batchFilter.addActionListener(event -> batchSorter.setRowFilter(batchFilter.getText().isBlank() ? null
                : RowFilter.regexFilter("(?i)" + Pattern.quote(batchFilter.getText().strip()), 0, 7, 8)));
        cards.add(page(bar(button("Select submissions", this::chooseSubmissions), button("Rubric", this::editRubric),
                button("Grade batch", this::gradeBatch), button("Cancel", this::cancel),
                button("Batch CSV", () -> export(new Reports.Csv(), "csv", true)),
                new JLabel("Filter + Enter"), batchFilter), scroll(batchTable)), PAGES[10]);
    }

    private void refreshNavigation() {
        String selected = navigation.getSelectedValue();
        navModel.clear();
        for (int i = 0; i < (mode.getSelectedIndex() == 0 ? 10 : PAGES.length); i++) navModel.addElement(PAGES[i]);
        navigation.setSelectedValue(selected == null || !navModel.contains(selected) ? PAGES[0] : selected, true);
    }

    private void chooseProject() {
        Path path = choosePath(false, JFileChooser.FILES_AND_DIRECTORIES);
        if (path != null) load(path, false);
    }

    private record Loaded(Project project, Analysis.Result analysis, String dependencies) {}

    private void load(Path path, boolean refresh) {
        work("Analyzing " + path.getFileName(), () -> {
            var loaded = Project.load(path);
            var result = new Analysis.JavaAnalyzer().analyze(loaded);
            return new Loaded(loaded, result, Visuals.dependencies(result.types()));
        }, loaded -> {
            if (!refresh) stopMonitor();
            project = loaded.project();
            analysis = loaded.analysis();
            compiled = null;
            projectName.setText(project.location().getFileName().toString());
            projectName.setToolTipText(project.location().toString());
            renderAnalysis(loaded.dependencies());
            recordHistory();
        });
    }

    private void renderAnalysis(String dependencies) {
        var root = new DefaultMutableTreeNode(projectName.getText());
        for (String path : project.sources().keySet()) {
            var parent = root;
            String[] parts = path.replace('\\', '/').split("/");
            for (int i = 0; i < parts.length - 1; i++) {
                DefaultMutableTreeNode child = null;
                for (int j = 0; j < parent.getChildCount(); j++) {
                    var candidate = (DefaultMutableTreeNode) parent.getChildAt(j);
                    if (parts[i].equals(candidate.getUserObject())) { child = candidate; break; }
                }
                if (child == null) { child = new DefaultMutableTreeNode(parts[i]); parent.add(child); }
                parent = child;
            }
            parent.add(new DefaultMutableTreeNode(new SourceNode(parts[parts.length - 1], path)));
        }
        sourceTree.setModel(new DefaultTreeModel(root));
        showSource(project.sources().keySet().iterator().next(), 1);
        model(findings).setRowCount(0);
        for (var f : analysis.findings()) model(findings).addRow(new Object[]{
                f.severity(), f.rule(), f.file(), f.line(), f.message(), f.recommendation()});
        model(metrics).setRowCount(0);
        for (var m : analysis.metrics()) model(metrics).addRow(new Object[]{
                m.owner(), m.method(), m.complexity(), m.lines(), m.parameters(), m.nesting()});
        diagnostics.setText("");
        model(outcomes).setRowCount(0);
        uml.setTypes(analysis.types());
        dependencyView.setText(dependencies);
        renderScore();
        renderChecklist();
    }

    private void renderScore() {
        if (analysis == null) return;
        int score = analysis.score(compiled, weights);
        var scores = analysis.scores(compiled);
        gauge.score = score;
        gauge.scores = scores;
        gauge.repaint();
        String rating = score >= 90 ? "Excellent" : score >= 80 ? "Good" : score >= 70 ? "Fair"
                : score >= 60 ? "Needs Improvement" : "Critical";
        var out = new StringBuilder(score + "/100   " + rating + "\n"
                + project.sources().size() + " source files · " + analysis.findings().size() + " findings\n\n");
        for (var category : Analysis.Category.values()) out.append(category).append("  ")
                .append(scores.containsKey(category) ? scores.get(category) + "/100" : "NOT EVALUATED")
                .append("  (").append(weights.get(category)).append("%)\n");
        out.append("\nFiles with most findings\n");
        analysis.findings().stream().collect(java.util.stream.Collectors.groupingBy(Analysis.Finding::file,
                TreeMap::new, java.util.stream.Collectors.counting())).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(10)
                .forEach(e -> out.append(e.getKey()).append("  ").append(e.getValue()).append('\n'));
        out.append("\nFinding deductions before category floor\n");
        analysis.findings().stream().filter(f -> Analysis.deduction(f.severity()) > 0).forEach(f ->
                out.append('-').append(Analysis.deduction(f.severity())).append("  ").append(f.rule())
                        .append("  ").append(f.file()).append(':').append(f.line()).append('\n'));
        overview.setText(out.toString());
        overview.setCaretPosition(0);
    }

    private void renderChecklist() {
        var out = new StringBuilder();
        for (String topic : topics) {
            var evidence = analysis == null ? List.<Analysis.Evidence>of() : analysis.evidence().stream()
                    .filter(e -> e.topic().equals(topic)).toList();
            var best = evidence.stream().map(Analysis.Evidence::status).min(Comparator.comparingInt(s -> switch (s) {
                case DETECTED -> 0; case PARTIALLY_DETECTED -> 1; case NEEDS_MANUAL_REVIEW -> 2; case NOT_DETECTED -> 3;
            })).orElse(Analysis.Status.NOT_DETECTED);
            out.append(topic).append("  ·  ").append(best.toString().replace('_', ' ')).append('\n');
            for (var item : evidence) out.append("  ").append(item.owner()).append("  ").append(item.file())
                    .append(':').append(item.line()).append("  ").append(item.explanation())
                    .append("\n    ").append(item.snippet()).append('\n');
            out.append('\n');
        }
        checklist.setText(out.toString());
        checklist.setCaretPosition(0);
    }

    private record SourceNode(String label, String path) {
        @Override public String toString() { return label; }
    }

    private void openFinding() {
        int selected = findings.getSelectedRow();
        if (selected < 0) return;
        int row = findings.convertRowIndexToModel(selected);
        openSource(Objects.toString(model(findings).getValueAt(row, 2)),
                ((Number) model(findings).getValueAt(row, 3)).longValue());
    }

    private void openSource(String path, long line) {
        navigation.setSelectedValue(PAGES[1], true);
        showSource(path, line);
    }

    private String shownPath;
    private String shownSource;

    private void showSource(String path, long line) {
        if (project == null || !project.sources().containsKey(path)) return;
        String code = project.sources().get(path);
        if (!Objects.equals(shownPath, path) || !Objects.equals(shownSource, code)) {
            shownPath = path;
            shownSource = code;
            editor.setText(code);
            var doc = editor.getStyledDocument();
            var matcher = HIGHLIGHT.matcher(code);
            while (matcher.find()) {
                var style = new SimpleAttributeSet();
                String token = matcher.group();
                StyleConstants.setForeground(style, token.startsWith("/") ? Visuals.MUTED
                        : token.startsWith("\"") ? new Color(244, 192, 123) : Visuals.ACCENT);
                doc.setCharacterAttributes(matcher.start(), matcher.end() - matcher.start(), style, false);
            }
            int count = doc.getDefaultRootElement().getElementCount();
            var lines = new StringBuilder();
            for (int i = 1; i <= count; i++) lines.append(i).append('\n');
            lineNumbers.setText(lines.toString());
        }
        var root = editor.getDocument().getDefaultRootElement();
        int row = (int) Math.max(0, Math.min(line - 1, root.getElementCount() - 1));
        editor.setCaretPosition(root.getElement(row).getStartOffset());
    }

    private void editWeights() {
        var inputs = new LinkedHashMap<String, JTextField>();
        for (var category : Analysis.Category.values()) inputs.put(category.toString(),
                new JTextField(weights.get(category).toString()));
        if (!confirmForm("Quality weights", inputs)) return;
        try {
            int[] values = parseWeights(inputs);
            int i = 0;
            for (var category : Analysis.Category.values()) weights.put(category, values[i++]);
            renderScore();
        } catch (IllegalArgumentException ex) { error(ex); }
    }

    private void editChecklist() {
        var panel = new JPanel(new GridLayout(0, 2, 6, 6));
        var checks = Analysis.TOPICS.stream().map(topic -> new JCheckBox(topic, topics.contains(topic))).toList();
        checks.forEach(panel::add);
        if (JOptionPane.showConfirmDialog(this, panel, "PBO checklist", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            topics.clear();
            checks.stream().filter(AbstractButton::isSelected).map(AbstractButton::getText).forEach(topics::add);
            renderChecklist();
        }
    }

    private void chooseStarter() {
        Path path = choosePath(false, JFileChooser.FILES_AND_DIRECTORIES);
        if (path == null) return;
        work("Reading starter code", () -> {
            Project template = Project.load(path);
            return Batch.documents(template, new Analysis.JavaAnalyzer().analyze(template), "");
        }, documents -> starter = documents);
    }

    private void compare(boolean across) {
        if (across && batch.isEmpty()) { status.setText("Grade a batch first."); return; }
        if (!across && !hasProject()) return;
        var documents = across ? batch.stream().flatMap(row -> row.documents().stream()).toList()
                : Batch.documents(project, analysis, "");
        var excluded = starter;
        double minimum = (Integer) threshold.getValue() / 100.0;
        work("Comparing Java sources", () -> Similarity.compare(documents, excluded, minimum, across), values -> {
            displayedMatches = values;
            heatmap.matches = values;
            heatmap.repaint();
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
        panel.setPreferredSize(new Dimension(850, 440));
        panel.setResizeWeight(.5);
        JOptionPane.showMessageDialog(this, panel, "Similarity review", JOptionPane.PLAIN_MESSAGE);
    }

    private int selectedTest() {
        int index = tests.getSelectedRow();
        return index < 0 ? -1 : tests.convertRowIndexToModel(index);
    }

    private void editTest(int index) {
        var previous = index < 0 ? new Grader.TestCase("Test " + (testCases.size() + 1), "", "",
                2000, 1, Grader.Comparison.NORMALIZED_WHITESPACE) : testCases.get(index);
        var name = new JTextField(previous.name());
        var input = new JTextArea(previous.input(), 4, 30);
        var output = new JTextArea(previous.output(), 4, 30);
        var timeout = new JTextField(Long.toString(previous.timeoutMs()));
        var weight = new JTextField(Integer.toString(previous.weight()));
        var comparison = new JComboBox<>(Grader.Comparison.values());
        comparison.setSelectedItem(previous.comparison());
        var form = new LinkedHashMap<String, JComponent>();
        form.put("Name", name);
        form.put("Standard input", scroll(input));
        form.put("Expected output", scroll(output));
        form.put("Timeout (ms)", timeout);
        form.put("Weight", weight);
        form.put("Comparison", comparison);
        if (!confirmForm("Test case", form)) return;
        try {
            var test = new Grader.TestCase(name.getText(), input.getText(), output.getText(),
                    Long.parseLong(timeout.getText()), Integer.parseInt(weight.getText()),
                    (Grader.Comparison) comparison.getSelectedItem());
            if (index < 0) testCases.add(test);
            else testCases.set(index, test);
            refreshTests();
        } catch (IllegalArgumentException ex) { error(ex); }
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

    private boolean approveExecution() {
        return JOptionPane.showConfirmDialog(this,
                "Run only programs you trust. ProcessBuilder is not a security sandbox.\n"
                + "The program can access files and resources available to this account.\nContinue?",
                "Confirm program execution", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private void grade(boolean execute) {
        if (!hasProject()) return;
        var cases = List.copyOf(testCases);
        if (execute && cases.isEmpty()) { status.setText("Add a test case first."); return; }
        if (execute && !approveExecution()) return;
        Project selected = project;
        String main = mainClass.getText().strip();
        work(execute ? "Running test cases" : "Compiling Java sources", () -> Grader.grade(selected, main, cases, execute),
                result -> {
                    compiled = result.compilation().success();
                    diagnostics.setText((compiled ? "Compilation successful" : "Compilation failed") + "\n"
                            + String.join("\n", result.compilation().diagnostics()));
                    model(outcomes).setRowCount(0);
                    for (var outcome : result.outcomes()) model(outcomes).addRow(new Object[]{
                            outcome.name(), outcome.status().toString().replace('_', ' '), outcome.stdout(), outcome.stderr()});
                    renderScore();
                    recordHistory();
                });
    }

    private void chooseSubmissions() {
        var chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        chooser.setMultiSelectionEnabled(true);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        submissions = Arrays.stream(chooser.getSelectedFiles()).map(java.io.File::toPath).distinct().toList();
        status.setText(submissions.size() + " submissions selected.");
    }

    private void editRubric() {
        var inputs = new LinkedHashMap<String, JTextField>();
        inputs.put("Functional correctness", new JTextField(Integer.toString(rubric.functional())));
        inputs.put("Code quality", new JTextField(Integer.toString(rubric.quality())));
        inputs.put("OOP", new JTextField(Integer.toString(rubric.oop())));
        inputs.put("Reliability", new JTextField(Integer.toString(rubric.reliability())));
        if (!confirmForm("Batch rubric", inputs)) return;
        try {
            int[] values = parseWeights(inputs);
            rubric = new Batch.Rubric(values[0], values[1], values[2], values[3]);
        } catch (IllegalArgumentException ex) { error(ex); }
    }

    private void gradeBatch() {
        if (submissions.isEmpty()) { status.setText("Select submissions first."); return; }
        var paths = submissions;
        var cases = List.copyOf(testCases);
        String main = mainClass.getText().strip();
        var selectedRubric = rubric;
        var selectedWeights = Map.copyOf(weights);
        var selectedTopics = Set.copyOf(topics);
        boolean execute = !cases.isEmpty() && approveExecution();
        work("Grading submissions", () -> Batch.grade(paths, main, cases, execute, selectedRubric,
                selectedWeights, selectedTopics, (count, total) ->
                        SwingUtilities.invokeLater(() -> status.setText("Graded " + count + " / " + total))),
                rows -> {
                    batch = rows;
                    model(batchTable).setRowCount(0);
                    for (var row : rows) model(batchTable).addRow(new Object[]{row.submission().toString(),
                            display(row.functional()), row.quality(), row.oop(), row.reliability(),
                            display(row.score()), "", "", row.details()});
                });
    }

    private void startMonitor() {
        if (!hasProject() || monitor != null) return;
        try {
            monitor = new Monitor(project.location(), () -> SwingUtilities.invokeLater(() -> requestRescan(true)),
                    ex -> SwingUtilities.invokeLater(() -> { stopMonitor(); error(ex); }));
            monitorStatus.setText("Watching " + project.location());
        } catch (IOException ex) { error(ex); }
    }

    private void pauseMonitor(boolean pause) {
        if (monitor == null) return;
        monitor.pause(pause);
        monitorStatus.setText(pause ? "Monitoring paused" : "Watching " + project.location());
    }

    private void stopMonitor() {
        if (monitor != null) {
            try { monitor.close(); }
            catch (IOException ex) { status.setText(ex.getMessage()); }
            monitor = null;
        }
        rescanPending = false;
        monitorStatus.setText("Monitoring stopped");
    }

    private void requestRescan(boolean automatic) {
        if (automatic && monitor == null) return;
        if (!hasProject()) return;
        if (active != null) { rescanPending = true; return; }
        load(project.location(), true);
    }

    private void recordHistory() {
        try { history.append(project.location().toString(), gauge.score, analysis.findings().size()); }
        catch (IOException ex) { error(ex); }
    }

    private void readHistory() {
        try {
            var rows = history.read();
            var out = new StringBuilder(rows.isEmpty() ? "No analyses recorded." : "");
            var previous = new HashMap<String, Reports.Snapshot>();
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
        } catch (IOException ex) { error(ex); }
    }

    private void export(Reports.ReportExporter exporter, String extension, boolean isBatch) {
        if (isBatch && batch.isEmpty()) { status.setText("Grade a batch first."); return; }
        if (!isBatch && !hasProject()) return;
        Path path = savePath(extension);
        if (path == null) return;
        var rows = new ArrayList<List<String>>();
        if (isBatch) {
            if (batchTable.isEditing() && !batchTable.getCellEditor().stopCellEditing()) return;
            rows.add(List.of("Submission", "Functional", "Quality", "OOP", "Reliability", "Rubric score",
                    "Override", "Final grade", "Note", "Diagnostics"));
            for (int modelRow = 0; modelRow < model(batchTable).getRowCount(); modelRow++) {
                var row = new ArrayList<String>();
                for (int j = 0; j < batchTable.getColumnCount(); j++)
                    row.add(Objects.toString(model(batchTable).getValueAt(modelRow, j), ""));
                row.add(7, row.get(6).isBlank() ? row.get(5) : row.get(6));
                rows.add(row);
            }
        } else {
            rows.add(List.of("Item", "Value", "File", "Line", "Details"));
            rows.add(List.of("Project", project.location().toString()));
            rows.add(List.of("Score", Integer.toString(gauge.score)));
            for (var category : Analysis.Category.values()) rows.add(List.of(category.toString(),
                    Objects.toString(gauge.scores.get(category), "NOT EVALUATED")));
            for (var finding : analysis.findings()) rows.add(List.of(finding.rule(), finding.severity().toString(),
                    finding.file(), Long.toString(finding.line()), finding.message() + " " + finding.recommendation()));
        }
        work("Exporting report", () -> { exporter.export(path, rows); return path; },
                file -> status.setText("Saved " + file));
    }

    private void exportPng(JComponent component) {
        if (!hasProject()) return;
        if (component.getWidth() <= 0 || component.getHeight() <= 0) {
            navigation.setSelectedValue(component == uml ? PAGES[6] : PAGES[0], true);
            cards.validate();
        }
        Path path = savePath("png");
        if (path == null) return;
        try { Visuals.png(component, path); status.setText("Saved " + path); }
        catch (IOException ex) { error(ex); }
    }

    private <T> void work(String label, Callable<T> action, Consumer<T> completed) {
        if (active != null) { status.setText("Another operation is running."); return; }
        status.setText(label + "…");
        active = new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return action.call(); }
            @Override protected void done() {
                active = null;
                try {
                    if (isCancelled()) status.setText(Grader.Status.CANCELLED.toString());
                    else {
                        T value = get();
                        status.setText(label + " complete.");
                        completed.accept(value);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    error(ex.getCause());
                } finally {
                    if (rescanPending) {
                        rescanPending = false;
                        requestRescan(false);
                    }
                }
            }
        };
        active.execute();
    }

    private void cancel() { if (active != null) active.cancel(true); }
    private boolean hasProject() {
        if (project != null) return true;
        status.setText("Open a project first.");
        return false;
    }
    private void error(Throwable ex) {
        status.setText("Operation failed.");
        JOptionPane.showMessageDialog(this, Objects.toString(ex.getMessage(), ex.toString()),
                "LabJudge Pro", JOptionPane.ERROR_MESSAGE);
    }

    private Path choosePath(boolean save, int selection) {
        var chooser = new JFileChooser();
        chooser.setFileSelectionMode(selection);
        int result = save ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
        return result == JFileChooser.APPROVE_OPTION ? chooser.getSelectedFile().toPath() : null;
    }

    private Path savePath(String extension) {
        Path path = choosePath(true, JFileChooser.FILES_ONLY);
        if (path == null) return null;
        if (!path.toString().toLowerCase(Locale.ROOT).endsWith("." + extension))
            path = path.resolveSibling(path.getFileName() + "." + extension);
        if (Files.exists(path) && JOptionPane.showConfirmDialog(this, "Replace " + path.getFileName() + "?",
                "Replace file", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return null;
        return path;
    }

    private boolean confirmForm(String title, Map<String, ? extends JComponent> inputs) {
        var form = new JPanel(new GridLayout(0, 2, 8, 8));
        inputs.forEach((label, input) -> { form.add(new JLabel(label)); form.add(input); });
        return JOptionPane.showConfirmDialog(this, form, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }

    private static int[] parseWeights(Map<String, JTextField> inputs) {
        int[] values = inputs.values().stream().mapToInt(input -> Integer.parseInt(input.getText().strip())).toArray();
        if (Arrays.stream(values).anyMatch(value -> value < 0 || value > 100)
                || Arrays.stream(values).sum() != 100) throw new Batch.InvalidRubricException();
        return values;
    }

    private static double sortableScore(Object value) {
        try { return Double.parseDouble(Objects.toString(value, "")); }
        catch (NumberFormatException ex) { return -1; }
    }

    private static String display(Double number) {
        return number == null ? "NOT EVALUATED" : String.format(Locale.ROOT, "%.1f", number);
    }
    private static String percent(double value) { return Math.round(value * 100) + "%"; }
    private static DefaultTableModel model(JTable table) { return (DefaultTableModel) table.getModel(); }
    private static JTable table(String... headers) {
        var model = new DefaultTableModel(headers, 0) {
            @Override public boolean isCellEditable(int row, int column) {
                return getColumnName(column).equals("Override") || getColumnName(column).equals("Note");
            }
            @Override public void setValueAt(Object value, int row, int column) {
                if (getColumnName(column).equals("Override") && value != null && !value.toString().isBlank()) {
                    try {
                        double score = Double.parseDouble(value.toString());
                        if (!Double.isFinite(score) || score < 0 || score > 100) throw new NumberFormatException();
                    } catch (NumberFormatException ex) {
                        JOptionPane.showMessageDialog(null, "Enter a grade between 0 and 100.");
                        return;
                    }
                }
                super.setValueAt(value, row, column);
            }
        };
        var table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        table.setRowHeight(25);
        table.setFillsViewportHeight(true);
        return table;
    }
    private static JTextArea text() {
        var area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        area.setBorder(new EmptyBorder(5, 7, 5, 7));
        return area;
    }
    private static JScrollPane scroll(Component component) { return new JScrollPane(component); }
    private static JSplitPane split(Component first, Component second) {
        var pane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, first, second);
        pane.setResizeWeight(.42);
        pane.setContinuousLayout(true);
        return pane;
    }
    private static JButton button(String label, Runnable action) {
        var button = new JButton(label);
        button.addActionListener(event -> action.run());
        return button;
    }
    private static JPanel bar(Component... components) {
        var bar = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
        for (Component component : components) bar.add(component);
        return bar;
    }
    private static JPanel page(Component header, Component body) {
        var panel = new JPanel(new BorderLayout(8, 8));
        panel.add(header, BorderLayout.NORTH);
        panel.add(body, BorderLayout.CENTER);
        return panel;
    }

    private static void theme() {
        try { UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel"); }
        catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) { }
        UIManager.put("control", Visuals.PANEL);
        UIManager.put("nimbusBase", Visuals.BASE);
        UIManager.put("nimbusLightBackground", Visuals.BASE);
        UIManager.put("text", Visuals.TEXT);
        UIManager.put("nimbusSelectedText", Visuals.TEXT);
        UIManager.put("nimbusSelectionBackground", new Color(36, 86, 96));
        UIManager.put("info", Visuals.PANEL);
        UIManager.put("Panel.background", Visuals.PANEL);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            theme();
            var app = new LabJudge();
            app.setVisible(true);
            if (args.length > 0) app.load(Path.of(args[0]), false);
        });
    }
}
