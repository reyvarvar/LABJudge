package labjudge.ui.charts;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.List;
import javax.swing.JPanel;
import labjudge.model.SimilarityMatch;
import labjudge.ui.theme.AppTheme;

public final class SimilarityHeatmapPanel extends JPanel {
    private List<SimilarityMatch> matches = List.of();

    public SimilarityHeatmapPanel() {
        setPreferredSize(new Dimension(280, 135));
        setOpaque(false);
    }

    public void setMatches(List<SimilarityMatch> values) {
        matches = List.copyOf(values);
        repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            AppTheme.antialias(g);
            if (matches.isEmpty()) {
                g.setColor(AppTheme.MUTED);
                g.drawString("No pairs to display", 12, 27);
                return;
            }
            int width = Math.max(1, (getWidth() - 20) / 12);
            for (int i = 0; i < Math.min(60, matches.size()); i++) {
                float value = (float) matches.get(i).score();
                g.setColor(new Color(.17f + value * .30f, .24f + value * .14f, .38f + value * .58f));
                g.fillRoundRect(10 + i % 12 * width, 8 + i / 12 * 23, Math.max(1, width - 4), 18, 7, 7);
            }
        } finally {
            g.dispose();
        }
    }
}
