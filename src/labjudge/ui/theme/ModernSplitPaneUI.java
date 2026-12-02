package labjudge.ui.theme;

import java.awt.Graphics;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;

public final class ModernSplitPaneUI extends BasicSplitPaneUI {
    @Override public BasicSplitPaneDivider createDefaultDivider() {
        return new BasicSplitPaneDivider(this) {
            @Override public void paint(Graphics graphics) {
                graphics.setColor(AppTheme.BASE);
                graphics.fillRect(0, 0, getWidth(), getHeight());
                graphics.setColor(AppTheme.BORDER);
                if (getWidth() > getHeight()) {
                    graphics.fillRoundRect(getWidth() / 2 - 14, getHeight() / 2, 28, 2, 2, 2);
                } else {
                    graphics.fillRoundRect(getWidth() / 2, getHeight() / 2 - 14, 2, 28, 2, 2);
                }
            }
        };
    }
}
