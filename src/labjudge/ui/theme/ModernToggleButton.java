package labjudge.ui.theme;

import java.awt.Graphics;
import javax.swing.JToggleButton;

public final class ModernToggleButton extends JToggleButton {
    public ModernToggleButton(String text, boolean selected) {
        super(text, selected);
        ModernButton.style(this);
    }

    @Override protected void paintComponent(Graphics graphics) {
        ModernButton.paintSurface(graphics, this, isSelected());
        super.paintComponent(graphics);
    }
}
