package labjudge.ui.theme;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.border.EmptyBorder;

public final class ModernButton extends JButton {
    private final boolean primary;

    public ModernButton(String label) { this(label, false); }

    public ModernButton(String label, boolean primary) {
        super(label);
        this.primary = primary;
        style(this);
    }

    static void style(AbstractButton button) {
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setRolloverEnabled(true);
        button.setBorder(new EmptyBorder(8, 11, 8, 11));
        button.setForeground(AppTheme.TEXT);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    @Override protected void paintComponent(Graphics graphics) {
        paintSurface(graphics, this, primary);
        super.paintComponent(graphics);
    }

    static void paintSurface(Graphics graphics, AbstractButton button, boolean highlighted) {
        var g = (Graphics2D) graphics.create();
        try {
            AppTheme.antialias(g);
            boolean hover = button.getModel().isRollover() || button.getModel().isPressed();
            Color base = highlighted ? AppTheme.INDIGO : AppTheme.PANEL;
            int width = button.getWidth() - 1;
            int height = button.getHeight() - 1;
            g.setColor(hover ? base.brighter() : base);
            g.fillRoundRect(0, 0, width, height, 11, 11);
            g.setColor(button.isFocusOwner() ? AppTheme.ACCENT : highlighted ? AppTheme.INDIGO : AppTheme.BORDER);
            g.drawRoundRect(0, 0, width, height, 11, 11);
        } finally {
            g.dispose();
        }
    }
}
