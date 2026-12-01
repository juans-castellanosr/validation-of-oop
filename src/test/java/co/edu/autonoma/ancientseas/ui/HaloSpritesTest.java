package co.edu.autonoma.ancientseas.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class HaloSpritesTest {

    private static final Color HALO = new Color(255, 214, 90, 150);

    @Test
    void theCachedGlowLooksLikeTheRadialGradientItReplaces() {
        double radius = 37.4;
        BufferedImage expected = render(g -> {
            Color clear = new Color(HALO.getRed(), HALO.getGreen(), HALO.getBlue(), 0);
            g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), (float) radius, new float[] {0.35f, 1f},
                    new Color[] {HALO, clear}, MultipleGradientPaint.CycleMethod.NO_CYCLE));
            g.fill(new Ellipse2D.Double(-radius, -radius, radius * 2, radius * 2));
        });
        HaloSprites halos = new HaloSprites();
        BufferedImage first = render(g -> halos.paint(g, radius, HALO));
        BufferedImage cached = render(g -> halos.paint(g, radius, HALO));

        assertTrue(maxChannelDifference(expected, first) <= 12, "max difference " + maxChannelDifference(expected, first));
        assertTrue(maxChannelDifference(first, cached) == 0, "the cached copy must match the first one");
    }

    @Test
    void aRotatedTransformStillGetsAGlow() {
        HaloSprites halos = new HaloSprites();
        BufferedImage image = render(g -> {
            g.rotate(0.4);
            halos.paint(g, 20, HALO);
        });

        assertTrue((image.getRGB(160, 120) & 0xffffff) != 0, "the glow centre must be painted");
    }

    private static BufferedImage render(Consumer<Graphics2D> painter) {
        BufferedImage image = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.scale(1.25, 0.9);
        g.translate(160 / 1.25, 120 / 0.9);
        painter.accept(g);
        g.dispose();
        return image;
    }

    private static int maxChannelDifference(BufferedImage a, BufferedImage b) {
        int max = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int p = a.getRGB(x, y);
                int q = b.getRGB(x, y);
                for (int shift = 0; shift <= 16; shift += 8) {
                    max = Math.max(max, Math.abs(((p >> shift) & 0xff) - ((q >> shift) & 0xff)));
                }
            }
        }
        return max;
    }
}
