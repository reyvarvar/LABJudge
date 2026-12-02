package labjudge.ui.theme;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.Arrays;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import labjudge.exception.InvalidRubricException;
import static labjudge.ui.theme.SwingComponents.*;

public final class SwingComponents {
    private SwingComponents() {}

    public static int[] parseWeights(Map<String, JTextField> inputs) {
        int[] values = inputs.values().stream().mapToInt(input -> Integer.parseInt(input.getText().strip())).toArray();
        if (Arrays.stream(values).anyMatch(value -> value < 0 || value > 100)
                || Arrays.stream(values).sum() != 100) throw new InvalidRubricException();
        return values;
    }

    public static DefaultTableModel model(JTable table) { return (DefaultTableModel) table.getModel(); }

    public static JTable table(String... headers) {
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
        AppTheme.styleTable(table);
        table.setFillsViewportHeight(true);
        return table;
    }

    public static JTextArea text() {
        var area = new JTextArea();
        area.setEditable(false);
        area.setBackground(AppTheme.PANEL);
        area.setForeground(AppTheme.TEXT);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        area.setBorder(new EmptyBorder(5, 7, 5, 7));
        return area;
    }

    public static JScrollPane scroll(Component component) { return AppTheme.scroll(component); }

    public static JSplitPane split(Component first, Component second) {
        var pane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, first, second);
        AppTheme.styleSplit(pane);
        pane.setResizeWeight(.42);
        pane.setContinuousLayout(true);
        return pane;
    }

    public static JButton button(String label, Runnable action) {
        var button = new ModernButton(label);
        button.addActionListener(event -> action.run());
        return button;
    }

    public static JPanel bar(Component... components) {
        var bar = new JPanel(new FlowLayout(FlowLayout.LEADING, 9, 7));
        bar.setOpaque(false);
        for (Component component : components) bar.add(component);
        return bar;
    }

    public static JPanel page(Component header, Component body) {
        var panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.add(header, BorderLayout.NORTH);
        panel.add(body, BorderLayout.CENTER);
        return panel;
    }

    public static JPanel card(String title, JComponent content) {
        var panel = new RoundedPanel(new BorderLayout(8, 8));
        var heading = new JLabel(title);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 15f));
        panel.add(heading, BorderLayout.NORTH);
        panel.add(content);
        return panel;
    }
}
