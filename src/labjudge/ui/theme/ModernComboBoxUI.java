package labjudge.ui.theme;

import java.awt.Graphics;
import java.awt.Rectangle;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.plaf.basic.BasicComboBoxUI;

public final class ModernComboBoxUI extends BasicComboBoxUI {
    @Override protected JButton createArrowButton() {
        var arrow = new ModernButton("▾");
        arrow.setFocusable(false);
        return arrow;
    }

    @Override public void paintCurrentValueBackground(Graphics graphics, Rectangle bounds, boolean focused) {
        graphics.setColor(AppTheme.PANEL);
        graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
    }

    @Override protected void installDefaults() {
        super.installDefaults();
        comboBox.setBackground(AppTheme.PANEL);
        comboBox.setForeground(AppTheme.TEXT);
        comboBox.setBorder(BorderFactory.createLineBorder(AppTheme.BORDER));
    }

    @Override protected javax.swing.plaf.basic.ComboPopup createPopup() {
        var popup = super.createPopup();
        popup.getList().setBackground(AppTheme.PANEL);
        popup.getList().setForeground(AppTheme.TEXT);
        popup.getList().setSelectionBackground(AppTheme.SELECTION);
        popup.getList().setSelectionForeground(AppTheme.TEXT);
        return popup;
    }
}
