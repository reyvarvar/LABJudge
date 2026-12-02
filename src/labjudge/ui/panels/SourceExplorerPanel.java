package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.util.Objects;
import java.util.regex.Pattern;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.JTree;
import javax.swing.border.EmptyBorder;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import labjudge.ui.theme.AppTheme;
import static labjudge.ui.theme.SwingComponents.*;

public final class SourceExplorerPanel extends JPanel {
    public static final String TITLE = "Source Explorer";
    private final WorkspaceSession session;
    private static final Pattern HIGHLIGHT = Pattern.compile(
            "//[^\\n]*|/\\*[\\s\\S]*?\\*/|\"(?:\\\\.|[^\"\\\\])*\"|"
            + "\\b(?:package|import|public|private|protected|static|final|class|interface|record|enum|abstract|"
            + "extends|implements|new|return|if|else|while|for|try|catch|throw|throws|int|void|boolean|null)\\b");
    private final JTextPane editor = new JTextPane();
    private final JTextArea lineNumbers = text();
    private final JTree sourceTree = new JTree(new DefaultMutableTreeNode("Open a project"));
    private String shownPath;
    private String shownSource;

    SourceExplorerPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        editor.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        editor.setEditable(false);
        lineNumbers.setFont(editor.getFont());
        lineNumbers.setBackground(AppTheme.PANEL);
        lineNumbers.setBorder(new EmptyBorder(3, 8, 0, 8));
        var codeScroll = scroll(editor);
        codeScroll.setRowHeaderView(lineNumbers);
        sourceTree.addTreeSelectionListener(event -> {
            Object item = sourceTree.getLastSelectedPathComponent();
            if (item instanceof DefaultMutableTreeNode node && node.getUserObject() instanceof SourceNode source)
                showSource(source.path(), 1);
        });
        var explorer = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, scroll(sourceTree), codeScroll);
        AppTheme.styleSplit(explorer);
        explorer.setDividerLocation(240);
        add(explorer, BorderLayout.CENTER);
    }

    void showSource(String path, long line) {
        if (session.project() == null || !session.project().sources().containsKey(path)) return;
        String code = session.project().sources().get(path);
        if (!Objects.equals(shownPath, path) || !Objects.equals(shownSource, code)) {
            shownPath = path;
            shownSource = code;
            editor.setText(code);
            var doc = editor.getStyledDocument();
            var matcher = HIGHLIGHT.matcher(code);
            while (matcher.find()) {
                var style = new SimpleAttributeSet();
                String token = matcher.group();
                StyleConstants.setForeground(style, token.startsWith("/") ? AppTheme.MUTED
                        : token.startsWith("\"") ? new Color(244, 192, 123) : AppTheme.ACCENT);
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

    private record SourceNode(String label, String path) {
        @Override public String toString() { return label; }
    }

    void renderSources() {
        var root = new DefaultMutableTreeNode(session.project().location().getFileName().toString());
        for (String path : session.project().sources().keySet()) {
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
        showSource(session.project().sources().keySet().iterator().next(), 1);
    }
}
