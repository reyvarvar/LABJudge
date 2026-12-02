package labjudge.ui.theme;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;

public final class AppTheme {
    public static final Color BASE = Color.decode("#0F172A");
    public static final Color RAIL = Color.decode("#111827");
    public static final Color PANEL = Color.decode("#1E293B");
    public static final Color BORDER = Color.decode("#334155");
    public static final Color TEXT = Color.decode("#F8FAFC");
    public static final Color MUTED = Color.decode("#94A3B8");
    public static final Color ACCENT = Color.decode("#3B82F6");
    public static final Color INDIGO = Color.decode("#6366F1");
    public static final Color SUCCESS = Color.decode("#4ADE80");
    public static final Color WARNING = Color.decode("#FBBF24");
    public static final Color CRITICAL = Color.decode("#FB7185");
    public static final Color SELECTION = Color.decode("#253E68");

    private AppTheme() {}

    public static void install() {
        try {
            UIManager.setLookAndFeel(new javax.swing.plaf.nimbus.NimbusLookAndFeel());
        } catch (UnsupportedLookAndFeelException ex) {
            throw new IllegalStateException("Nimbus is unavailable", ex);
        }
        put("control", PANEL);
        put("nimbusBase", BASE);
        put("nimbusLightBackground", BASE);
        put("nimbusFocus", ACCENT);
        put("nimbusSelectionBackground", SELECTION);
        put("nimbusSelectedText", TEXT);
        put("Panel.background", BASE);
        put("text", TEXT);
        put("info", PANEL);
        for (String component : new String[]{"Label", "Button", "ComboBox", "ToggleButton", "CheckBox",
                "List", "Tree", "TextArea", "TextPane", "TextField", "Table", "TableHeader", "ToolTip"}) {
            put(component + ".foreground", TEXT);
            UIManager.put(component + ".font", new FontUIResource(Font.SANS_SERIF, Font.PLAIN, 13));
        }
    }

    private static void put(String key, Color color) {
        UIManager.put(key, new ColorUIResource(color));
    }

    public static void antialias(Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    public static JScrollPane scroll(Component view) {
        var pane = new JScrollPane(view);
        pane.setBorder(BorderFactory.createLineBorder(BORDER));
        pane.getViewport().setBackground(PANEL);
        pane.getVerticalScrollBar().setUI(new ModernScrollBarUI());
        pane.getHorizontalScrollBar().setUI(new ModernScrollBarUI());
        return pane;
    }

    public static void styleSplit(JSplitPane split) {
        split.setUI(new ModernSplitPaneUI());
        split.setDividerSize(8);
        split.setBorder(null);
        split.setOpaque(false);
    }

    public static void styleTable(JTable table) {
        table.setRowHeight(34);
        table.setBackground(PANEL);
        table.setForeground(TEXT);
        table.setShowGrid(false);
        table.setSelectionBackground(SELECTION);
        table.setSelectionForeground(TEXT);
        table.setDefaultRenderer(Object.class, new StatusCellRenderer());
        JTableHeader header = table.getTableHeader();
        header.setBackground(RAIL);
        header.setForeground(MUTED);
        header.setFont(header.getFont().deriveFont(Font.BOLD, 12f));
        header.setBorder(null);
        header.setPreferredSize(new java.awt.Dimension(0, 36));
        header.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable owner, Object value,
                    boolean selected, boolean focused, int row, int column) {
                super.getTableCellRendererComponent(owner, value, false, false, row, column);
                setBorder(new EmptyBorder(4, 10, 4, 6));
                setBackground(RAIL);
                setForeground(MUTED);
                setFont(header.getFont());
                Icon sortIcon = null;
                if (owner.getRowSorter() != null) {
                    int modelColumn = owner.convertColumnIndexToModel(column);
                    for (var key : owner.getRowSorter().getSortKeys()) {
                        if (key.getColumn() != modelColumn) continue;
                        sortIcon = UIManager.getIcon(key.getSortOrder() == SortOrder.ASCENDING
                                ? "Table.ascendingSortIcon" : "Table.descendingSortIcon");
                        break;
                    }
                }
                setIcon(sortIcon);
                setHorizontalTextPosition(SwingConstants.LEADING);
                return this;
            }
        });
    }
}
