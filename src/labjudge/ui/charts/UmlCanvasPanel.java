package labjudge.ui.charts;

import java.awt.BasicStroke;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JPanel;
import labjudge.model.JavaType;
import labjudge.ui.theme.AppTheme;

public final class UmlCanvasPanel extends JPanel {
    private final Map<String, Point2D.Double> positions = new LinkedHashMap<>();
    private final Consumer<JavaType> open;
    private List<JavaType> types = List.of();
    private String filter = "";
    private double zoom = 1;
    private double xOffset;
    private double yOffset;
    private Point previous;
    private String selected;

    public UmlCanvasPanel(Consumer<JavaType> open) {
        this.open = open;
        setBackground(AppTheme.BASE);
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent event) {
                previous = event.getPoint();
                selected = hit(event.getPoint()).map(JavaType::name).orElse(null);
            }
            @Override public void mouseDragged(MouseEvent event) {
                if (previous == null) return;
                double dx = event.getX() - previous.x, dy = event.getY() - previous.y;
                if (selected == null) { xOffset += dx; yOffset += dy; }
                else {
                    var point = positions.get(selected);
                    if (point != null) { point.x += dx / zoom; point.y += dy / zoom; }
                }
                previous = event.getPoint();
                repaint();
            }
            @Override public void mouseClicked(MouseEvent event) {
                hit(event.getPoint()).ifPresent(open);
            }
            @Override public void mouseWheelMoved(MouseWheelEvent event) {
                double next = Math.max(.2, Math.min(3, zoom * Math.pow(1.12, -event.getWheelRotation())));
                xOffset = event.getX() - (event.getX() - xOffset) * next / zoom;
                yOffset = event.getY() - (event.getY() - yOffset) * next / zoom;
                zoom = next;
                repaint();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
    }

    public void setTypes(List<JavaType> values) { types = values; reset(); }
    public void filter(String value) { filter = value.strip(); reset(); }
    private List<JavaType> visible() {
        return types.stream().filter(t -> t.name().startsWith(filter)).toList();
    }
    public void reset() {
        xOffset = yOffset = 0;
        zoom = 1;
        positions.clear();
        var visible = visible();
        double y = 24;
        for (int i = 0; i < visible.size(); i += 3) {
            int height = 0;
            for (int j = i; j < Math.min(i + 3, visible.size()); j++) {
                positions.put(visible.get(j).name(), new Point2D.Double(24 + (j - i) * 300, y));
                height = Math.max(height, height(visible.get(j)));
            }
            y += height + 60;
        }
        repaint();
    }
    private int height(JavaType type) { return 51 + 17 * type.members().size(); }
    private Optional<JavaType> hit(Point point) {
        double x = (point.x - xOffset) / zoom, y = (point.y - yOffset) / zoom;
        return visible().stream().filter(type -> {
            var p = positions.get(type.name());
            return p != null && new Rectangle2D.Double(p.x, p.y, 255, height(type)).contains(x, y);
        }).reduce((first, second) -> second);
    }
    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        AppTheme.antialias(g);
        var transform = AffineTransform.getTranslateInstance(xOffset, yOffset);
        transform.scale(zoom, zoom);
        g.transform(transform);
        var visible = visible();
        for (JavaType type : visible) {
            var start = positions.get(type.name());
            for (JavaType target : visible) {
                boolean parent = refers(type.parents(), target.name());
                if (type == target || (!parent && !refers(type.dependencies(), target.name()))) continue;
                var end = positions.get(target.name());
                double x1 = start.x + 127, y1 = start.y + height(type) / 2.0;
                double x2 = end.x + 127, y2 = end.y + height(target) / 2.0;
                double dx = x2 - x1, dy = y2 - y1;
                double edge = Math.max(Math.abs(dx) / 127, Math.abs(dy) / (height(target) / 2.0));
                if (edge > 0) { x2 -= dx / edge; y2 -= dy / edge; }
                g.setColor(parent ? AppTheme.ACCENT : AppTheme.MUTED);
                g.setStroke(parent && !target.kind().equals("INTERFACE") ? new BasicStroke(1.5f)
                        : new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[]{6, 4}, 0));
                g.draw(new Line2D.Double(x1, y1, x2, y2));
                var arrow = new Path2D.Double();
                arrow.moveTo(0, 0); arrow.lineTo(-13, -6); arrow.lineTo(-13, 6); arrow.closePath();
                var rotate = AffineTransform.getTranslateInstance(x2, y2);
                rotate.rotate(Math.atan2(dy, dx));
                g.fill(rotate.createTransformedShape(arrow));
            }
        }
        for (JavaType type : visible) {
            var point = positions.get(type.name());
            int x = (int) point.x, y = (int) point.y;
            g.setColor(AppTheme.PANEL);
            g.fillRoundRect(x, y, 255, height(type), 10, 10);
            g.setColor(AppTheme.ACCENT);
            g.drawString(type.kind() + " · " + shortName(type.name()), x + 10, y + 25);
            var clip = g.getClip();
            g.clipRect(x, y, 252, height(type));
            g.setColor(AppTheme.TEXT);
            int line = y + 49;
            for (String member : type.members()) {
                g.drawString(member, x + 10, line);
                line += 17;
            }
            g.setClip(clip);
        }
        g.dispose();
    }

    private static boolean refers(Set<String> references, String name) {
        for (String reference : references) {
            if (Arrays.stream(reference.split("[^\\p{javaJavaIdentifierPart}.$]+"))
                    .anyMatch(value -> value.equals(name) || value.equals(shortName(name)))) return true;
        }
        return false;
    }
    private static String shortName(String name) { return name.substring(name.lastIndexOf('.') + 1); }
}
