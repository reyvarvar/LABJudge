package labjudge.ui.theme;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.plaf.basic.BasicScrollBarUI;

public final class ModernScrollBarUI extends BasicScrollBarUI {
    @Override protected void configureScrollBarColors() {
        scrollBarWidth = 9;
    }

    @Override protected JButton createDecreaseButton(int orientation) { return hiddenButton(); }
    @Override protected JButton createIncreaseButton(int orientation) { return hiddenButton(); }

    private static JButton hiddenButton() {
        var button = new JButton();
        var size = new Dimension(0, 0);
        button.setMinimumSize(size);
        button.setPreferredSize(size);
        button.setMaximumSize(size);
        return button;
    }

    @Override protected void paintTrack(Graphics graphics, JComponent component, Rectangle bounds) {
        graphics.setColor(AppTheme.BASE);
        graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
    }

    @Override protected void paintThumb(Graphics graphics, JComponent component, Rectangle bounds) {
        if (bounds.isEmpty() || !component.isEnabled()) return;
        var g = (Graphics2D) graphics.create();
        try {
            AppTheme.antialias(g);
            g.setColor(isThumbRollover() ? AppTheme.MUTED : AppTheme.BORDER);
            g.fillRoundRect(bounds.x + 2, bounds.y + 2, Math.max(1, bounds.width - 4),
                    Math.max(1, bounds.height - 4), 6, 6);
        } finally {
            g.dispose();
        }
    }
}
