package labjudge.report;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.swing.JComponent;

public final class PngExporter {
    public static void export(JComponent component, Path file) throws IOException {
        var image = new BufferedImage(Math.max(1, component.getWidth()), Math.max(1, component.getHeight()),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(component.getParent() == null ? component.getBackground()
                    : component.getParent().getBackground());
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            component.paint(graphics);
        } finally { graphics.dispose(); }
        if (!ImageIO.write(image, "png", file.toFile())) throw new IOException("PNG encoder unavailable");
    }
}
