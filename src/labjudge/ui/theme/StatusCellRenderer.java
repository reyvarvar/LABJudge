package labjudge.ui.theme;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JTable;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;

final class StatusCellRenderer extends DefaultTableCellRenderer {
    private Color badge;

    StatusCellRenderer() {
        setBorder(new EmptyBorder(0, 10, 0, 10));
    }

    @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                              boolean focused, int row, int column) {
        super.getTableCellRendererComponent(table, value, selected, false, row, column);
        setBorder(new EmptyBorder(0, 10, 0, 10));
        setBackground(selected ? AppTheme.SELECTION : row % 2 == 0 ? AppTheme.PANEL : AppTheme.RAIL);
        String header = table.getColumnName(column);
        badge = switch (header) {
            case "Status", "Severity", "Review" -> color(getText().replace('_', ' '));
            default -> null;
        };
        setForeground(badge == null ? AppTheme.TEXT : badge);
        setFont(table.getFont().deriveFont(badge == null ? Font.PLAIN : Font.BOLD));
        return this;
    }

    @Override protected void paintComponent(Graphics source) {
        if (badge == null) {
            super.paintComponent(source);
            return;
        }
        var g = (Graphics2D) source.create();
        try {
            AppTheme.antialias(g);
            g.setColor(getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(new Color(badge.getRed(), badge.getGreen(), badge.getBlue(), 36));
            int width = Math.max(0, Math.min(getWidth() - 12, g.getFontMetrics().stringWidth(getText()) + 16));
            g.fillRoundRect(5, 5, width, getHeight() - 10, 11, 11);
            g.clipRect(10, 0, Math.max(0, width - 9), getHeight());
            g.setFont(getFont());
            g.setColor(badge);
            g.drawString(getText(), 12, (getHeight() + g.getFontMetrics().getAscent()
                    - g.getFontMetrics().getDescent()) / 2);
        } finally {
            g.dispose();
        }
    }

    private static Color color(String status) {
        return switch (status) {
            case "ACCEPTED" -> AppTheme.SUCCESS;
            case "CRITICAL", "HIGH", "WRONG ANSWER", "COMPILE ERROR", "RUNTIME ERROR",
                 "OUTPUT LIMIT EXCEEDED", "TIME LIMIT EXCEEDED" -> AppTheme.CRITICAL;
            case "MEDIUM", "NEEDS REVIEW", "CANCELLED" -> AppTheme.WARNING;
            case "LOW" -> Color.decode("#93C5FD");
            default -> AppTheme.MUTED;
        };
    }
}
