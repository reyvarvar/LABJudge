package labjudge.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.border.EmptyBorder;
import labjudge.ui.panels.BatchGradingPanel;
import labjudge.ui.panels.OverviewPanel;
import labjudge.ui.panels.WorkspaceSession;
import labjudge.ui.theme.AppTheme;
import labjudge.ui.theme.ModernButton;
import labjudge.ui.theme.ModernComboBoxUI;
import labjudge.ui.theme.ModernToggleButton;

public final class MainFrame extends JFrame {
    private static final int SIDEBAR_WIDTH = 206;
    private final JPanel cards = new JPanel(new CardLayout());
    private final JLabel title = new JLabel(OverviewPanel.TITLE);
    private final JLabel status = new JLabel("Import a Java file, project folder, or ZIP to begin.");
    private final DefaultListModel<String> items = new DefaultListModel<>();
    private final JList<String> navigation = new JList<>(items);
    private final JComboBox<Path> projects = new JComboBox<>();
    private final JToggleButton lecturer = new ModernToggleButton("Lecturer", false);
    private final WorkspaceSession session;
    private final Map<String, JPanel> pages;
    private Path currentProject;
    private int hovered = -1;

    public MainFrame() {
        super("LabJudge Pro");
        session = new WorkspaceSession(this, status::setText, this::navigate, this::selectProject);
        pages = session.pages();
        pages.forEach((name, panel) -> cards.add(panel, name));
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(960, 610));
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1270, screen.width), Math.min(780, Math.max(610, screen.height - 45)));
        setLocationRelativeTo(null);

        var content = new JPanel(new BorderLayout(0, 16));
        content.setBackground(AppTheme.BASE);
        content.setBorder(new EmptyBorder(16, 22, 12, 22));
        content.add(header(), BorderLayout.NORTH);
        content.add(cards, BorderLayout.CENTER);
        status.setForeground(AppTheme.MUTED);
        status.setBorder(new EmptyBorder(8, 0, 0, 0));
        content.add(status, BorderLayout.SOUTH);

        var shell = new JPanel(new BorderLayout());
        shell.add(sidebar(), BorderLayout.WEST);
        shell.add(content, BorderLayout.CENTER);
        setContentPane(shell);
        refreshNavigation();
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) { session.close(); }
        });
    }

    public void open(Path path) { session.load(path, false); }

    private JPanel header() {
        var header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));
        header.add(title, BorderLayout.CENTER);
        var controls = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 2));
        controls.setOpaque(false);
        projects.setUI(new ModernComboBoxUI());
        projects.setPreferredSize(new Dimension(155, 34));
        projects.setToolTipText("Select a previously imported project");
        projects.setRenderer((list, value, index, selected, focus) -> {
            var cell = new DefaultListCellRenderer();
            var label = value == null ? "Select project" : String.valueOf(value.getFileName());
            cell.getListCellRendererComponent(list, label, index, selected, false);
            cell.setToolTipText(value == null ? null : value.toString());
            return cell;
        });
        projects.addActionListener(event -> {
            if (projects.getSelectedItem() instanceof Path path && !path.equals(currentProject)) {
                open(path);
                projects.setSelectedItem(currentProject);
            }
        });
        var importButton = new ModernButton("Import", true);
        importButton.addActionListener(event -> session.chooseProject());
        controls.add(projects);
        controls.add(importButton);
        controls.add(modeSelector());
        header.add(controls, BorderLayout.EAST);
        return header;
    }

    private JPanel modeSelector() {
        var student = new ModernToggleButton("Student", true);
        var group = new ButtonGroup();
        group.add(student);
        group.add(lecturer);
        var modes = new JPanel(new GridLayout(1, 2, 2, 0));
        modes.setOpaque(false);
        for (JToggleButton button : new JToggleButton[]{student, lecturer}) {
            button.setMargin(new Insets(4, 5, 4, 5));
            button.addActionListener(event -> refreshNavigation());
            modes.add(button);
        }
        return modes;
    }

    private JPanel sidebar() {
        var panel = new JPanel(new BorderLayout(0, 19));
        panel.setBackground(AppTheme.RAIL);
        panel.setPreferredSize(new Dimension(SIDEBAR_WIDTH, 0));
        panel.setBorder(new EmptyBorder(19, 12, 12, 12));
        var brand = new JLabel("LabJudge Pro");
        brand.setBorder(new EmptyBorder(0, 8, 0, 0));
        brand.setFont(brand.getFont().deriveFont(Font.BOLD, 19f));
        panel.add(brand, BorderLayout.NORTH);
        navigation.setBackground(AppTheme.RAIL);
        navigation.setFixedCellHeight(39);
        navigation.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        navigation.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        navigation.setCellRenderer(this::navigationCell);
        var hover = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent event) {
                int index = navigation.locationToIndex(event.getPoint());
                hovered = index >= 0 && navigation.getCellBounds(index, index).contains(event.getPoint()) ? index : -1;
                navigation.repaint();
            }

            @Override public void mouseExited(MouseEvent event) {
                hovered = -1;
                navigation.repaint();
            }
        };
        navigation.addMouseMotionListener(hover);
        navigation.addMouseListener(hover);
        navigation.addListSelectionListener(event -> {
            String page = navigation.getSelectedValue();
            if (page == null || event.getValueIsAdjusting()) return;
            title.setText(page);
            ((CardLayout) cards.getLayout()).show(cards, page);
            session.onPageShown(page);
        });
        var scroll = AppTheme.scroll(navigation);
        scroll.setBorder(null);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private Component navigationCell(JList<? extends String> list, String value, int index,
                                     boolean selected, boolean focused) {
        var label = new JLabel(value);
        label.setOpaque(true);
        label.setFont(list.getFont().deriveFont(selected ? Font.BOLD : Font.PLAIN));
        label.setForeground(selected || index == hovered ? AppTheme.TEXT : AppTheme.MUTED);
        label.setBackground(selected ? AppTheme.SELECTION : index == hovered ? AppTheme.PANEL : AppTheme.RAIL);
        var marker = BorderFactory.createMatteBorder(0, 3, 0, 0,
                selected ? AppTheme.ACCENT : label.getBackground());
        label.setBorder(BorderFactory.createCompoundBorder(marker, new EmptyBorder(0, 9, 0, 5)));
        return label;
    }

    private void refreshNavigation() {
        String current = navigation.getSelectedValue();
        items.clear();
        for (String page : pages.keySet()) {
            if (lecturer.isSelected() || !page.equals(BatchGradingPanel.TITLE)) items.addElement(page);
        }
        navigate(current != null && items.contains(current) ? current : OverviewPanel.TITLE);
    }

    private void navigate(String page) { navigation.setSelectedValue(page, true); }

    private void selectProject(Path project) {
        currentProject = project;
        boolean present = false;
        for (int i = 0; i < projects.getItemCount(); i++) present |= project.equals(projects.getItemAt(i));
        if (!present) projects.addItem(project);
        projects.setSelectedItem(project);
    }
}
