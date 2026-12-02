package labjudge;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.*;

final class Visuals {
    static final Color BASE = new Color(15, 23, 37);
    static final Color PANEL = new Color(25, 36, 54);
    static final Color TEXT = new Color(229, 237, 249);
    static final Color MUTED = new Color(152, 170, 195);
    static final Color ACCENT = new Color(79, 222, 187);

    static void png(JComponent component, Path file) throws IOException {
        var image = new BufferedImage(Math.max(1, component.getWidth()), Math.max(1, component.getHeight()),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try { component.paint(graphics); } finally { graphics.dispose(); }
        if (!ImageIO.write(image, "png", file.toFile())) throw new IOException("PNG encoder unavailable");
    }

    static final class Gauge extends JPanel {
        int score = -1;
        Map<Analysis.Category, Integer> scores = Map.of();
        Gauge() { setPreferredSize(new Dimension(620, 210)); setBackground(PANEL); }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            var g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(BASE);
            g.drawOval(30, 28, 145, 145);
            g.setColor(ACCENT);
            if (score >= 0) g.drawArc(30, 28, 145, 145, 90, -score * 360 / 100);
            g.setFont(getFont().deriveFont(Font.BOLD, 40f));
            String value = score < 0 ? "—" : Integer.toString(score);
            g.drawString(value, 103 - g.getFontMetrics().stringWidth(value) / 2, 114);
            g.setFont(getFont().deriveFont(Font.BOLD, 12f));
            int y = 42, bar = Math.max(30, getWidth() - 403);
            for (var category : Analysis.Category.values()) {
                g.setColor(TEXT);
                g.drawString(category.toString(), 219, y);
                Integer points = scores.get(category);
                g.setColor(BASE);
                g.fillRoundRect(354, y - 9, bar, 7, 7, 7);
                g.setColor(ACCENT);
                if (points != null) g.fillRoundRect(354, y - 9, bar * points / 100, 7, 7, 7);
                g.drawString(points == null ? "—" : points.toString(), 364 + bar, y);
                y += 32;
            }
            g.dispose();
        }
    }

    static final class Heatmap extends JPanel {
        List<Similarity.Match> matches = List.of();
        Heatmap() { setPreferredSize(new Dimension(280, 130)); setBackground(PANEL); }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            int width = Math.max(1, (getWidth() - 20) / 12);
            for (int i = 0; i < Math.min(60, matches.size()); i++) {
                float value = (float) matches.get(i).score();
                graphics.setColor(new Color(0.15f + value * .58f, .26f + value * .26f, .34f - value * .13f));
                graphics.fillRoundRect(10 + i % 12 * width, 8 + i / 12 * 23, Math.max(1, width - 3), 20, 5, 5);
            }
        }
    }

    static final class Uml extends JPanel {
        private final Map<String, Point2D.Double> positions = new LinkedHashMap<>();
        private final Consumer<Analysis.Type> open;
        private List<Analysis.Type> types = List.of();
        private String filter = "";
        private double zoom = 1;
        private double xOffset;
        private double yOffset;
        private Point previous;
        private String selected;

        Uml(Consumer<Analysis.Type> open) {
            this.open = open;
            setBackground(BASE);
            MouseAdapter mouse = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent event) {
                    previous = event.getPoint();
                    selected = hit(event.getPoint()).map(Analysis.Type::name).orElse(null);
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

        void setTypes(List<Analysis.Type> values) { types = values; reset(); }
        void filter(String value) { filter = value.strip(); reset(); }
        private List<Analysis.Type> visible() {
            return types.stream().filter(t -> t.name().startsWith(filter)).toList();
        }
        void reset() {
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
        private int height(Analysis.Type type) { return 51 + 17 * type.members().size(); }
        private Optional<Analysis.Type> hit(Point point) {
            double x = (point.x - xOffset) / zoom, y = (point.y - yOffset) / zoom;
            return visible().stream().filter(type -> {
                var p = positions.get(type.name());
                return p != null && new Rectangle2D.Double(p.x, p.y, 255, height(type)).contains(x, y);
            }).reduce((first, second) -> second);
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            var g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            var transform = AffineTransform.getTranslateInstance(xOffset, yOffset);
            transform.scale(zoom, zoom);
            g.transform(transform);
            var visible = visible();
            for (Analysis.Type type : visible) {
                var start = positions.get(type.name());
                for (Analysis.Type target : visible) {
                    boolean parent = refers(type.parents(), target.name());
                    if (type == target || (!parent && !refers(type.dependencies(), target.name()))) continue;
                    var end = positions.get(target.name());
                    double x1 = start.x + 127, y1 = start.y + height(type) / 2.0;
                    double x2 = end.x + 127, y2 = end.y + height(target) / 2.0;
                    double dx = x2 - x1, dy = y2 - y1;
                    double edge = Math.max(Math.abs(dx) / 127, Math.abs(dy) / (height(target) / 2.0));
                    if (edge > 0) { x2 -= dx / edge; y2 -= dy / edge; }
                    g.setColor(parent ? ACCENT : MUTED);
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
            for (Analysis.Type type : visible) {
                var point = positions.get(type.name());
                int x = (int) point.x, y = (int) point.y;
                g.setColor(PANEL);
                g.fillRoundRect(x, y, 255, height(type), 10, 10);
                g.setColor(ACCENT);
                g.drawString(type.kind() + " · " + shortName(type.name()), x + 10, y + 25);
                var clip = g.getClip();
                g.clipRect(x, y, 252, height(type));
                g.setColor(TEXT);
                int line = y + 49;
                for (String member : type.members()) {
                    g.drawString(member, x + 10, line);
                    line += 17;
                }
                g.setClip(clip);
            }
            g.dispose();
        }
    }

    static String dependencies(List<Analysis.Type> types) {
        var edges = new TreeMap<String, Set<String>>();
        for (var type : types) {
            var targets = new TreeSet<String>();
            for (var target : types) if (type != target && (refers(type.parents(), target.name())
                    || refers(type.dependencies(), target.name()))) targets.add(target.name());
            edges.put(type.name(), targets);
        }
        var seen = new HashSet<String>();
        var active = new LinkedHashSet<String>();
        var cycles = new TreeSet<String>();
        for (String type : edges.keySet()) visit(type, edges, seen, active, cycles);
        var coupling = new PriorityQueue<Map.Entry<String, Set<String>>>(
                Comparator.<Map.Entry<String, Set<String>>>comparingInt(e -> e.getValue().size()).reversed()
                        .thenComparing(Map.Entry::getKey));
        coupling.addAll(edges.entrySet());
        var result = new StringBuilder("Circular dependencies\n");
        result.append(cycles.isEmpty() ? "None detected\n" : String.join("\n", cycles) + "\n");
        result.append("\nOutgoing coupling\n");
        while (!coupling.isEmpty()) {
            var entry = coupling.remove();
            result.append(entry.getKey()).append("  ").append(entry.getValue().size()).append('\n');
        }
        return result.toString();
    }

    private static void visit(String type, Map<String, Set<String>> edges, Set<String> seen,
                              Set<String> active, Set<String> cycles) {
        if (active.contains(type)) {
            var chain = new ArrayList<>(active);
            cycles.add(String.join(" → ", chain.subList(chain.indexOf(type), chain.size())) + " → " + type);
            return;
        }
        if (!seen.add(type)) return;
        active.add(type);
        for (String target : edges.get(type)) visit(target, edges, seen, active, cycles);
        active.remove(type);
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
