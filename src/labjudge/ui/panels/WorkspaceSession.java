package labjudge.ui.panels;

import java.awt.Component;
import java.awt.GridLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import labjudge.analyzer.DependencyAnalyzer;
import labjudge.analyzer.QualityAnalyzer;
import labjudge.model.AnalysisResult;
import labjudge.model.GradingStatus;
import labjudge.model.Project;
import static labjudge.ui.theme.SwingComponents.*;

public final class WorkspaceSession {
    private final Component owner;
    private final Consumer<String> feedback;
    private final Consumer<String> navigation;
    private final Consumer<Path> projectChanged;

    private Project project;
    private AnalysisResult analysis;
    private Boolean compiled;
    private SwingWorker<?, ?> active;
    private boolean rescanPending;

    private final OverviewPanel overview;
    private final SourceExplorerPanel source;
    private final CodeQualityPanel quality;
    private final SimilarityPanel similarity;
    private final OopChecklistPanel oop;
    private final GraderPanel grader;
    private final BatchGradingPanel batch;
    private final UmlPanel uml;
    private final MonitorPanel monitor;
    private final HistoryPanel history;
    private final ReportsPanel reports;

    public WorkspaceSession(Component owner, Consumer<String> feedback, Consumer<String> navigation,
                            Consumer<Path> projectChanged) {
        this.owner = owner;
        this.feedback = feedback;
        this.navigation = navigation;
        this.projectChanged = projectChanged;
        overview = new OverviewPanel(this);
        source = new SourceExplorerPanel(this);
        quality = new CodeQualityPanel(this);
        similarity = new SimilarityPanel(this);
        oop = new OopChecklistPanel(this);
        grader = new GraderPanel(this);
        batch = new BatchGradingPanel(this);
        uml = new UmlPanel(this);
        monitor = new MonitorPanel(this);
        history = new HistoryPanel(this);
        reports = new ReportsPanel(this);
    }

    public Map<String, JPanel> pages() {
        var pages = new LinkedHashMap<String, JPanel>();
        pages.put(OverviewPanel.TITLE, overview);
        pages.put(SourceExplorerPanel.TITLE, source);
        pages.put(CodeQualityPanel.TITLE, quality);
        pages.put(SimilarityPanel.TITLE, similarity);
        pages.put(OopChecklistPanel.TITLE, oop);
        pages.put(GraderPanel.TITLE, grader);
        pages.put(UmlPanel.TITLE, uml);
        pages.put(MonitorPanel.TITLE, monitor);
        pages.put(HistoryPanel.TITLE, history);
        pages.put(ReportsPanel.TITLE, reports);
        pages.put(BatchGradingPanel.TITLE, batch);
        return Collections.unmodifiableMap(pages);
    }

    public void onPageShown(String page) {
        if (page.equals(HistoryPanel.TITLE)) history.readHistory();
    }

    public void close() {
        clearPendingRescan();
        cancel();
        monitor.stopMonitor();
    }

    void clearPendingRescan() { rescanPending = false; }
    Project project() { return project; }
    AnalysisResult analysis() { return analysis; }
    Boolean compiled() { return compiled; }
    void setCompiled(boolean value) { compiled = value; }
    void status(String message) { feedback.accept(message); }
    void navigate(String page) { navigation.accept(page); }

    void openSource(String path, long line) {
        navigate(SourceExplorerPanel.TITLE);
        source.showSource(path, line);
    }

    private record Loaded(Project project, AnalysisResult analysis, String dependencies) {}
    OverviewPanel overview() { return overview; }
    SourceExplorerPanel source() { return source; }
    CodeQualityPanel quality() { return quality; }
    SimilarityPanel similarity() { return similarity; }
    OopChecklistPanel oop() { return oop; }
    GraderPanel grader() { return grader; }
    BatchGradingPanel batch() { return batch; }
    UmlPanel uml() { return uml; }
    MonitorPanel monitor() { return monitor; }
    HistoryPanel history() { return history; }
    ReportsPanel reports() { return reports; }

    public void chooseProject() {
        Path path = choosePath(false, JFileChooser.FILES_AND_DIRECTORIES);
        if (path != null) load(path, false);
    }

    public void load(Path path, boolean refresh) {
        work("Analyzing " + path.getFileName(), () -> {
            var loaded = Project.load(path);
            var result = new QualityAnalyzer().analyze(loaded);
            return new Loaded(loaded, result, DependencyAnalyzer.summarize(result.types()));
        }, loaded -> {
            if (!refresh) monitor().stopMonitor();
            project = loaded.project();
            analysis = loaded.analysis();
            compiled = null;
            projectChanged.accept(project.location());
            source().renderSources();
            quality().renderFindings();
            grader().clearResults();
            uml.renderDiagram(analysis.types(), loaded.dependencies());
            overview().renderScore();
            oop().renderChecklist();
            history().recordHistory();
        });
    }

    void requestRescan(boolean automatic) {
        if (automatic && !monitor().isMonitoring()) return;
        if (!hasProject()) return;
        if (active != null) { rescanPending = true; return; }
        load(project.location(), true);
    }

    <T> void work(String label, Callable<T> action, Consumer<T> completed) {
        if (active != null) { status("Another operation is running."); return; }
        status(label + "…");
        active = new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return action.call(); }
            @Override protected void done() {
                active = null;
                try {
                    if (isCancelled()) status(GradingStatus.CANCELLED.toString());
                    else {
                        T value = get();
                        status(label + " complete.");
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

    void cancel() { if (active != null) active.cancel(true); }

    boolean hasProject() {
        if (project != null) return true;
        status("Open a project first.");
        return false;
    }

    void error(Throwable ex) {
        status("Operation failed.");
        JOptionPane.showMessageDialog(owner, Objects.toString(ex.getMessage(), ex.toString()),
                "LabJudge Pro", JOptionPane.ERROR_MESSAGE);
    }

    Path choosePath(boolean save, int selection) {
        var chooser = new JFileChooser();
        chooser.setFileSelectionMode(selection);
        int result = save ? chooser.showSaveDialog(owner) : chooser.showOpenDialog(owner);
        return result == JFileChooser.APPROVE_OPTION ? chooser.getSelectedFile().toPath() : null;
    }

    Path savePath(String extension) {
        Path path = choosePath(true, JFileChooser.FILES_ONLY);
        if (path == null) return null;
        if (!path.toString().toLowerCase(Locale.ROOT).endsWith("." + extension))
            path = path.resolveSibling(path.getFileName() + "." + extension);
        if (Files.exists(path) && JOptionPane.showConfirmDialog(owner, "Replace " + path.getFileName() + "?",
                "Replace file", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return null;
        return path;
    }

    boolean confirmForm(String title, Map<String, ? extends JComponent> inputs) {
        var form = new JPanel(new GridLayout(0, 2, 8, 8));
        inputs.forEach((label, input) -> { form.add(new JLabel(label)); form.add(input); });
        return JOptionPane.showConfirmDialog(owner, form, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }
}
