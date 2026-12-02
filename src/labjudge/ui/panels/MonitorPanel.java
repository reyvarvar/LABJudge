package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.io.IOException;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import labjudge.monitor.LiveProjectMonitor;
import static labjudge.ui.theme.SwingComponents.*;

public final class MonitorPanel extends JPanel {
    public static final String TITLE = "Live Monitor";
    private final WorkspaceSession session;
    private final JLabel monitorStatus = new JLabel("Monitoring stopped");
    private LiveProjectMonitor monitor;

    MonitorPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        add(page(bar(button("Start", this::startMonitor), button("Pause", () -> pauseMonitor(true)),
                button("Resume", () -> pauseMonitor(false)), button("Stop", this::stopMonitor),
                button("Rescan", () -> session.requestRescan(false))), monitorStatus), BorderLayout.CENTER);
    }

    private void startMonitor() {
        if (!session.hasProject() || monitor != null) return;
        try {
            monitor = new LiveProjectMonitor(session.project().location(), () -> SwingUtilities.invokeLater(() -> session.requestRescan(true)),
                    ex -> SwingUtilities.invokeLater(() -> { stopMonitor(); session.error(ex); }));
            monitorStatus.setText("Watching " + session.project().location());
        } catch (IOException ex) { session.error(ex); }
    }

    private void pauseMonitor(boolean pause) {
        if (monitor == null) return;
        monitor.pause(pause);
        monitorStatus.setText(pause ? "Monitoring paused" : "Watching " + session.project().location());
    }

    void stopMonitor() {
        if (monitor != null) {
            try { monitor.close(); }
            catch (IOException ex) { session.status(ex.getMessage()); }
            monitor = null;
        }
        session.clearPendingRescan();
        monitorStatus.setText("Monitoring stopped");
    }

    boolean isMonitoring() { return monitor != null; }
}
