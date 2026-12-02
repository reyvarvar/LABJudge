package labjudge;

import java.nio.file.Path;
import javax.swing.SwingUtilities;
import labjudge.ui.MainFrame;
import labjudge.ui.theme.AppTheme;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            AppTheme.install();
            var frame = new MainFrame();
            frame.setVisible(true);
            if (args.length > 0) frame.open(Path.of(args[0]));
        });
    }
}
