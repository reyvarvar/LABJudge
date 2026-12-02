package labjudge.ui.charts;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JPanel;
import labjudge.ui.theme.AppTheme;

public final class ScoreGaugePanel extends JPanel {
    private int score = -1;

    public ScoreGaugePanel() {
        setOpaque(false);
        setPreferredSize(new Dimension(190, 160));
    }

    public int score() { return score; }

    public void setScore(int value) {
        score = value;
        repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            AppTheme.antialias(g);
            int size = Math.max(1, Math.min(getWidth(), getHeight()) - 22);
            int x = (getWidth() - size) / 2, y = (getHeight() - size) / 2;
            g.setStroke(new BasicStroke(9, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(AppTheme.BORDER);
            g.drawOval(x, y, size, size);
            if (score >= 0) {
                g.setPaint(new GradientPaint(x, y, AppTheme.ACCENT, x + size, y + size, AppTheme.INDIGO));
                g.drawArc(x, y, size, size, 90, -(int) Math.round(score * 3.6));
            }
            g.setFont(getFont().deriveFont(Font.BOLD, 38f));
            g.setColor(AppTheme.TEXT);
            center(g, score < 0 ? "—" : Integer.toString(score), y + size / 2 + 7);
            g.setColor(AppTheme.MUTED);
            g.setFont(getFont().deriveFont(12f));
            center(g, score < 0 ? "Awaiting analysis" : "out of 100", y + size / 2 + 27);
        } finally {
            g.dispose();
        }
    }

    private void center(Graphics2D g, String text, int y) {
        g.drawString(text, (getWidth() - g.getFontMetrics().stringWidth(text)) / 2, y);
    }
}
