package co.edu.autonoma.ancientseas.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Transparency;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Paints the soft glow around a creature. The glow never changes for a given colour and on-screen size, so
 * it is rasterized once per size at device resolution and then copied with a whole-pixel offset. In the
 * browser runtime a radial gradient fill costs about 2 ms each while such a copy costs a fraction of that;
 * the 45 glows of a game frame took about 36 ms. The least recently used sizes are dropped once the cache
 * holds about four million pixels (16 MB). Used on the event dispatch thread only.
 */
final class HaloSprites {

    private static final float SOLID_FRACTION = 0.35f;
    private static final long PIXEL_BUDGET = 4_000_000L;

    private record Key(int argb, int radiusX, int radiusY) {
    }

    private final Map<Key, BufferedImage> sprites = new LinkedHashMap<>(64, 0.75f, true);
    private long cachedPixels;

    /**
     * Paints a glow centred on the user-space origin, fading from {@code color} to transparent at
     * {@code radius}.
     *
     * @param g      where to paint; its transform must not rotate or shear, otherwise the glow is drawn
     *               directly
     * @param radius the outer radius in user space
     * @param color  the colour at the centre, alpha included
     */
    void paint(Graphics2D g, double radius, Color color) {
        AffineTransform transform = g.getTransform();
        int type = transform.getType() & ~(AffineTransform.TYPE_TRANSLATION | AffineTransform.TYPE_MASK_SCALE);
        if (type != 0 || transform.getScaleX() <= 0 || transform.getScaleY() <= 0) {
            paintDirect(g, radius, color);
            return;
        }
        int radiusX = (int) Math.round(radius * transform.getScaleX());
        int radiusY = (int) Math.round(radius * transform.getScaleY());
        if (radiusX < 1 || radiusY < 1) {
            return;
        }
        BufferedImage sprite = sprite(g, new Key(color.getRGB(), radiusX, radiusY), color);
        Point2D centre = transform.transform(new Point2D.Double(), null);
        g.setTransform(AffineTransform.getTranslateInstance(Math.round(centre.getX()) - radiusX,
                Math.round(centre.getY()) - radiusY));
        g.drawImage(sprite, 0, 0, null);
        g.setTransform(transform);
    }

    private BufferedImage sprite(Graphics2D target, Key key, Color color) {
        BufferedImage sprite = sprites.get(key);
        if (sprite != null) {
            return sprite;
        }
        sprite = rasterize(target, key, color);
        sprites.put(key, sprite);
        cachedPixels += (long) sprite.getWidth() * sprite.getHeight();
        Iterator<Map.Entry<Key, BufferedImage>> eldest = sprites.entrySet().iterator();
        while (cachedPixels > PIXEL_BUDGET && sprites.size() > 1) {
            BufferedImage evicted = eldest.next().getValue();
            cachedPixels -= (long) evicted.getWidth() * evicted.getHeight();
            eldest.remove();
        }
        return sprite;
    }

    private static BufferedImage rasterize(Graphics2D target, Key key, Color color) {
        BufferedImage sprite = target.getDeviceConfiguration().createCompatibleImage(2 * key.radiusX(),
                2 * key.radiusY(), Transparency.TRANSLUCENT);
        Graphics2D g = sprite.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.translate(key.radiusX(), key.radiusY());
            g.scale(key.radiusX(), key.radiusY());
            paintDirect(g, 1, color);
        } finally {
            g.dispose();
        }
        return sprite;
    }

    /**
     * Paints the glow as its radial gradient, without the sprite cache. Used where the target draws gradients
     * natively (the browser canvas), so caching pixels would only add rasterization and uploads.
     *
     * @param g      where to paint
     * @param radius the outer radius in user space
     * @param color  the colour at the centre, alpha included
     */
    static void paintGradient(Graphics2D g, double radius, Color color) {
        paintDirect(g, radius, color);
    }

    private static void paintDirect(Graphics2D g, double radius, Color color) {
        Color clear = new Color(color.getRed(), color.getGreen(), color.getBlue(), 0);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), (float) radius,
                new float[] {SOLID_FRACTION, 1f}, new Color[] {color, clear}, MultipleGradientPaint.CycleMethod.NO_CYCLE));
        g.fill(new Ellipse2D.Double(-radius, -radius, radius * 2, radius * 2));
    }
}
