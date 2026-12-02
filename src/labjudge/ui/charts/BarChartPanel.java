package labjudge.ui.charts;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.Map;
import javax.swing.JPanel;
import labjudge.model.QualityCategory;
import labjudge.ui.theme.AppTheme;

public final class BarChartPanel extends JPanel {
    private Map<QualityCategory, Integer> scores = Map.of();

    public BarChartPanel() {
        setOpaque(false);
        setPreferredSize(new Dimension(300, 160));
    }

    public Map<QualityCategory, Integer> scores() { return scores; }

    public void setScores(Map<QualityCategory, Integer> values) {
        scores = Map.copyOf(values);
        repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            AppTheme.antialias(g);
            g.setFont(getFont().deriveFont(12f));
            int step = Math.max(20, getHeight() / QualityCategory.values().length);
            int width = Math.max(1, getWidth() - 146);
            int y = 16;
            for (QualityCategory category : QualityCategory.values()) {
                String label = category.name().charAt(0) + category.name().substring(1).toLowerCase(java.util.Locale.ROOT);
                Integer score = scores.get(category);
                g.setColor(AppTheme.MUTED);
                g.drawString(label, 2, y);
                g.setColor(AppTheme.BORDER);
                g.fillRoundRect(111, y - 7, width, 6, 6, 6);
                g.setColor(AppTheme.ACCENT);
                if (score != null) g.fillRoundRect(111, y - 7, width * score / 100, 6, 6, 6);
                g.setColor(AppTheme.TEXT);
                g.drawString(score == null ? "—" : score.toString(), 120 + width, y);
                y += step;
            }
        } finally {
            g.dispose();
        }
    }
}
