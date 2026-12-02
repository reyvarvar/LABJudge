package labjudge.ui.panels;

import java.awt.BorderLayout;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import labjudge.model.JavaType;
import labjudge.ui.charts.UmlCanvasPanel;
import static labjudge.ui.theme.SwingComponents.*;

public final class UmlPanel extends JPanel {
    public static final String TITLE = "UML & Dependencies";
    private final WorkspaceSession session;
    private final UmlCanvasPanel uml;
    private final JTextArea dependencyView = text();

    UmlPanel(WorkspaceSession session) {
        super(new BorderLayout());
        this.session = session;
        uml = new UmlCanvasPanel(type -> session.openSource(type.file(), type.line()));
        var filter = new JTextField(16);
        add(page(bar(new JLabel("Package prefix"), filter, button("Filter", () -> uml.filter(filter.getText())),
                button("Auto layout / Reset", uml::reset), button("Export PNG", () -> session.reports().exportPng(uml))),
                split(uml, scroll(dependencyView))), BorderLayout.CENTER);
    }

    UmlCanvasPanel canvas() { return uml; }

    void renderDiagram(List<JavaType> types, String dependencies) {
        uml.setTypes(types);
        dependencyView.setText(dependencies);
    }
}
