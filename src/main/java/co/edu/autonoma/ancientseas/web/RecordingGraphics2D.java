package co.edu.autonoma.ancientseas.web;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.LinearGradientPaint;
import java.awt.Paint;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ImageObserver;
import java.awt.image.RenderedImage;
import java.awt.image.renderable.RenderableImage;
import java.text.AttributedCharacterIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A Graphics2D that records what the unchanged ocean renderer draws into a flat command buffer, so
 * one JavaScript call per frame can replay it with the browser's Canvas2D at device resolution.
 */
public final class RecordingGraphics2D extends Graphics2D {

    static final int OP_TRANSFORM = 1;
    static final int OP_COLOR = 2;
    static final int OP_LINEAR = 3;
    static final int OP_RADIAL = 4;
    static final int OP_ALPHA = 5;
    static final int OP_STROKE = 6;
    static final int OP_FILL = 7;
    static final int OP_DRAW = 8;
    static final int OP_IMAGE = 9;
    static final int OP_TEXT = 10;

    /** The command buffer and image registry shared by a frame's graphics objects. */
    public static final class Recorder {
        private double[] buffer = new double[1 << 16];
        private int length;
        private final StringBuilder strings = new StringBuilder();
        private int stringCount;
        /**
         * Frames an image may go undrawn before its upload is released, about ten seconds at 60 frames per
         * second. Images the renderer stops using, such as halo sprites its cache evicted or a background cached
         * for an old size, would otherwise stay referenced here and on the canvas side for the whole session.
         */
        static final int RELEASE_AFTER_FRAMES = 600;
        private static final int RELEASE_SCAN_EVERY = 60;
        private final Map<Image, Upload> uploads = new IdentityHashMap<>();
        private final List<Image> pendingUploads = new ArrayList<>();
        private final List<Integer> released = new ArrayList<>();
        private final Graphics2D metrics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
        private int nextImageId = 1;
        private long frame;
        private AffineTransform lastTransform;
        private Object lastPaint;
        private double lastAlpha = -1;
        private Stroke lastStroke;

        public void begin() {
            frame++;
            if (frame % RELEASE_SCAN_EVERY == 0) {
                uploads.values().removeIf(upload -> {
                    boolean stale = frame - upload.lastFrame > RELEASE_AFTER_FRAMES;
                    if (stale) {
                        released.add(upload.id);
                    }
                    return stale;
                });
            }
            length = 0;
            strings.setLength(0);
            stringCount = 0;
            lastTransform = null;
            lastPaint = null;
            lastAlpha = -1;
            lastStroke = null;
        }

        private void ensure(int more) {
            if (length + more > buffer.length) {
                buffer = Arrays.copyOf(buffer, Math.max(buffer.length * 2, length + more));
            }
        }

        void put(double v) {
            ensure(1);
            buffer[length++] = v;
        }

        int imageId(Image image) {
            Upload upload = uploads.get(image);
            if (upload == null) {
                upload = new Upload(nextImageId++);
                uploads.put(image, upload);
                pendingUploads.add(image);
            }
            upload.lastFrame = frame;
            return upload.id;
        }

        /**
         * Returns the recorded commands; only the first {@link #commandLength()} entries belong to this frame.
         * The array is reused by the next frame, so the caller must copy what it keeps.
         *
         * @return the command buffer
         */
        public double[] commands() {
            return buffer;
        }

        /**
         * Returns how many command entries this frame recorded.
         *
         * @return the count since {@link #begin()}
         */
        public int commandLength() {
            return length;
        }

        /**
         * Returns the texts this frame draws, separated by U+0001, in the order its text commands refer to them.
         *
         * @return the texts
         */
        public String texts() {
            return strings.toString();
        }

        /**
         * Returns and forgets the images first drawn since the last call, which the canvas side must receive
         * before the frame that uses them.
         *
         * @return the new images, possibly empty
         */
        public List<Image> takePendingUploads() {
            List<Image> images = List.copyOf(pendingUploads);
            pendingUploads.clear();
            return images;
        }

        /**
         * Returns the id the canvas side knows an uploaded image by.
         *
         * @param image an image recorded since the last release
         * @return its id
         */
        public int idOf(Image image) {
            return uploads.get(image).id;
        }

        /**
         * Returns and forgets the ids of uploads released since the last call, which the canvas side must drop.
         *
         * @return the released ids, possibly empty
         */
        public List<Integer> takeReleased() {
            List<Integer> ids = List.copyOf(released);
            released.clear();
            return ids;
        }

        private static final class Upload {
            private final int id;
            private long lastFrame;

            private Upload(int id) {
                this.id = id;
            }
        }
    }

    private static final Graphics2D METRICS = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();

    private final Recorder recorder;
    private AffineTransform transform;
    private Paint paint = Color.BLACK;
    private Composite composite = AlphaComposite.SrcOver;
    private Stroke stroke = new BasicStroke();
    private Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    private Color background = Color.BLACK;
    private final RenderingHints hints = new RenderingHints(null);

    public RecordingGraphics2D(Recorder recorder, AffineTransform initial) {
        this.recorder = recorder;
        this.transform = new AffineTransform(initial);
    }

    private RecordingGraphics2D(RecordingGraphics2D other) {
        this.recorder = other.recorder;
        this.transform = new AffineTransform(other.transform);
        this.paint = other.paint;
        this.composite = other.composite;
        this.stroke = other.stroke;
        this.font = other.font;
        this.background = other.background;
        this.hints.putAll(other.hints);
    }

    private void emitTransform(AffineTransform t) {
        Recorder r = recorder;
        if (t.equals(r.lastTransform)) {
            return;
        }
        r.lastTransform = new AffineTransform(t);
        r.put(OP_TRANSFORM);
        r.put(t.getScaleX());
        r.put(t.getShearY());
        r.put(t.getShearX());
        r.put(t.getScaleY());
        r.put(t.getTranslateX());
        r.put(t.getTranslateY());
    }

    private void emitAlpha() {
        double alpha = composite instanceof AlphaComposite ac ? ac.getAlpha() : 1;
        if (alpha != recorder.lastAlpha) {
            recorder.lastAlpha = alpha;
            recorder.put(OP_ALPHA);
            recorder.put(alpha);
        }
    }

    private void emitPaint() {
        if (paint == recorder.lastPaint && !(paint instanceof GradientPaint || paint instanceof LinearGradientPaint
                || paint instanceof RadialGradientPaint)) {
            return;
        }
        recorder.lastPaint = paint;
        Recorder r = recorder;
        if (paint instanceof Color c) {
            r.put(OP_COLOR);
            putColor(c);
        } else if (paint instanceof GradientPaint gp) {
            r.put(OP_LINEAR);
            r.put(gp.getPoint1().getX());
            r.put(gp.getPoint1().getY());
            r.put(gp.getPoint2().getX());
            r.put(gp.getPoint2().getY());
            r.put(2);
            r.put(0);
            putColor(gp.getColor1());
            r.put(1);
            putColor(gp.getColor2());
        } else if (paint instanceof LinearGradientPaint lp) {
            r.put(OP_LINEAR);
            r.put(lp.getStartPoint().getX());
            r.put(lp.getStartPoint().getY());
            r.put(lp.getEndPoint().getX());
            r.put(lp.getEndPoint().getY());
            putStops(lp.getFractions(), lp.getColors());
        } else if (paint instanceof RadialGradientPaint rp) {
            r.put(OP_RADIAL);
            r.put(rp.getCenterPoint().getX());
            r.put(rp.getCenterPoint().getY());
            r.put(rp.getRadius());
            r.put(rp.getFocusPoint().getX());
            r.put(rp.getFocusPoint().getY());
            putStops(rp.getFractions(), rp.getColors());
        } else {
            r.put(OP_COLOR);
            putColor(Color.GRAY);
        }
    }

    private void putStops(float[] fractions, Color[] colors) {
        recorder.put(fractions.length);
        for (int i = 0; i < fractions.length; i++) {
            recorder.put(fractions[i]);
            putColor(colors[i]);
        }
    }

    private void putColor(Color c) {
        recorder.put(c.getRed());
        recorder.put(c.getGreen());
        recorder.put(c.getBlue());
        recorder.put(c.getAlpha() / 255.0);
    }

    private void putPath(Shape shape) {
        Recorder r = recorder;
        int countAt = r.length;
        r.put(0);
        int segments = 0;
        double[] c = new double[6];
        PathIterator it = shape.getPathIterator(null);
        r.put(it.getWindingRule() == PathIterator.WIND_EVEN_ODD ? 1 : 0);
        for (; !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            r.put(type);
            int coords = switch (type) {
                case PathIterator.SEG_MOVETO, PathIterator.SEG_LINETO -> 2;
                case PathIterator.SEG_QUADTO -> 4;
                case PathIterator.SEG_CUBICTO -> 6;
                default -> 0;
            };
            for (int i = 0; i < coords; i++) {
                r.put(c[i]);
            }
            segments++;
        }
        r.buffer[countAt] = segments;
    }

    @Override
    public void fill(Shape s) {
        emitTransform(transform);
        emitAlpha();
        emitPaint();
        recorder.put(OP_FILL);
        putPath(s);
    }

    @Override
    public void draw(Shape s) {
        if (!(stroke instanceof BasicStroke bs)) {
            fill(stroke.createStrokedShape(s));
            return;
        }
        emitTransform(transform);
        emitAlpha();
        emitPaint();
        if (stroke != recorder.lastStroke) {
            recorder.lastStroke = stroke;
            recorder.put(OP_STROKE);
            recorder.put(bs.getLineWidth());
            recorder.put(bs.getEndCap());
            recorder.put(bs.getLineJoin());
            recorder.put(bs.getMiterLimit());
        }
        recorder.put(OP_DRAW);
        putPath(s);
    }

    @Override
    public boolean drawImage(Image img, AffineTransform xform, ImageObserver obs) {
        AffineTransform t = new AffineTransform(transform);
        if (xform != null) {
            t.concatenate(xform);
        }
        emitTransform(t);
        emitAlpha();
        recorder.put(OP_IMAGE);
        recorder.put(recorder.imageId(img));
        return true;
    }

    @Override
    public boolean drawImage(Image img, int x, int y, ImageObserver observer) {
        return drawImage(img, AffineTransform.getTranslateInstance(x, y), observer);
    }

    @Override
    public boolean drawImage(Image img, int x, int y, int width, int height, ImageObserver observer) {
        AffineTransform t = AffineTransform.getTranslateInstance(x, y);
        t.scale(width / (double) img.getWidth(null), height / (double) img.getHeight(null));
        return drawImage(img, t, observer);
    }

    @Override
    public boolean drawImage(Image img, int x, int y, Color bgcolor, ImageObserver observer) {
        return drawImage(img, x, y, observer);
    }

    @Override
    public boolean drawImage(Image img, int x, int y, int width, int height, Color bgcolor, ImageObserver observer) {
        return drawImage(img, x, y, width, height, observer);
    }

    @Override
    public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2,
            ImageObserver observer) {
        throw new UnsupportedOperationException("sub-image drawing is not used by the ocean renderer");
    }

    @Override
    public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2,
            Color bgcolor, ImageObserver observer) {
        throw new UnsupportedOperationException("sub-image drawing is not used by the ocean renderer");
    }

    @Override
    public void drawImage(BufferedImage img, BufferedImageOp op, int x, int y) {
        drawImage(op == null ? img : op.filter(img, null), x, y, null);
    }

    @Override
    public void drawRenderedImage(RenderedImage img, AffineTransform xform) {
        throw new UnsupportedOperationException("not used by the ocean renderer");
    }

    @Override
    public void drawRenderableImage(RenderableImage img, AffineTransform xform) {
        throw new UnsupportedOperationException("not used by the ocean renderer");
    }

    @Override
    public void drawString(String str, int x, int y) {
        drawString(str, (float) x, (float) y);
    }

    @Override
    public void drawString(String str, float x, float y) {
        emitTransform(transform);
        emitAlpha();
        emitPaint();
        recorder.put(OP_TEXT);
        if (recorder.stringCount > 0) {
            recorder.strings.append('\u0001');
        }
        recorder.strings.append(str);
        recorder.put(recorder.stringCount++);
        recorder.put(font.getSize2D());
        recorder.put(font.getStyle());
        recorder.put(x);
        recorder.put(y);
    }

    @Override
    public void drawString(AttributedCharacterIterator iterator, int x, int y) {
        throw new UnsupportedOperationException("not used by the ocean renderer");
    }

    @Override
    public void drawString(AttributedCharacterIterator iterator, float x, float y) {
        throw new UnsupportedOperationException("not used by the ocean renderer");
    }

    @Override
    public void drawGlyphVector(GlyphVector g, float x, float y) {
        fill(g.getOutline(x, y));
    }

    @Override
    public boolean hit(Rectangle rect, Shape s, boolean onStroke) {
        return transform.createTransformedShape(onStroke ? stroke.createStrokedShape(s) : s).intersects(rect);
    }

    @Override
    public GraphicsConfiguration getDeviceConfiguration() {
        if (GraphicsEnvironment.isHeadless()) {
            return METRICS.getDeviceConfiguration();
        }
        return GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
    }

    @Override
    public void setComposite(Composite comp) {
        composite = comp;
    }

    @Override
    public void setPaint(Paint p) {
        if (p != null) {
            paint = p;
        }
    }

    @Override
    public void setStroke(Stroke s) {
        stroke = s;
    }

    @Override
    public void setRenderingHint(RenderingHints.Key hintKey, Object hintValue) {
        hints.put(hintKey, hintValue);
    }

    @Override
    public Object getRenderingHint(RenderingHints.Key hintKey) {
        return hints.get(hintKey);
    }

    @Override
    public void setRenderingHints(Map<?, ?> newHints) {
        hints.clear();
        hints.putAll(newHints);
    }

    @Override
    public void addRenderingHints(Map<?, ?> newHints) {
        hints.putAll(newHints);
    }

    @Override
    public RenderingHints getRenderingHints() {
        return (RenderingHints) hints.clone();
    }

    @Override
    public void translate(int x, int y) {
        transform.translate(x, y);
    }

    @Override
    public void translate(double tx, double ty) {
        transform.translate(tx, ty);
    }

    @Override
    public void rotate(double theta) {
        transform.rotate(theta);
    }

    @Override
    public void rotate(double theta, double x, double y) {
        transform.rotate(theta, x, y);
    }

    @Override
    public void scale(double sx, double sy) {
        transform.scale(sx, sy);
    }

    @Override
    public void shear(double shx, double shy) {
        transform.shear(shx, shy);
    }

    @Override
    public void transform(AffineTransform tx) {
        transform.concatenate(tx);
    }

    @Override
    public void setTransform(AffineTransform tx) {
        transform = new AffineTransform(tx);
    }

    @Override
    public AffineTransform getTransform() {
        return new AffineTransform(transform);
    }

    @Override
    public Paint getPaint() {
        return paint;
    }

    @Override
    public Composite getComposite() {
        return composite;
    }

    @Override
    public void setBackground(Color color) {
        background = color;
    }

    @Override
    public Color getBackground() {
        return background;
    }

    @Override
    public Stroke getStroke() {
        return stroke;
    }

    @Override
    public void clip(Shape s) {
        throw new UnsupportedOperationException("clipping is not used by the ocean renderer");
    }

    /**
     * Returns the context text is measured in, built as a real {@code Graphics2D} builds it: the current scale
     * without its translation, and the current text antialiasing and fractional-metrics hints. Measuring in any
     * other context lays text out differently from the desktop's Java2D, for example key hints that drift
     * sideways at high pixel densities.
     */
    @Override
    public FontRenderContext getFontRenderContext() {
        Object textAntialiasing = hints.get(RenderingHints.KEY_TEXT_ANTIALIASING);
        if (textAntialiasing == null || textAntialiasing == RenderingHints.VALUE_TEXT_ANTIALIAS_DEFAULT) {
            textAntialiasing = hints.get(RenderingHints.KEY_ANTIALIASING) == RenderingHints.VALUE_ANTIALIAS_ON
                    ? RenderingHints.VALUE_TEXT_ANTIALIAS_ON : RenderingHints.VALUE_TEXT_ANTIALIAS_OFF;
        }
        Object fractional = hints.get(RenderingHints.KEY_FRACTIONALMETRICS) == RenderingHints.VALUE_FRACTIONALMETRICS_ON
                ? RenderingHints.VALUE_FRACTIONALMETRICS_ON : RenderingHints.VALUE_FRACTIONALMETRICS_OFF;
        return new FontRenderContext(withoutTranslation(), textAntialiasing, fractional);
    }

    private AffineTransform withoutTranslation() {
        return new AffineTransform(transform.getScaleX(), transform.getShearY(), transform.getShearX(),
                transform.getScaleY(), 0, 0);
    }

    @Override
    public Graphics create() {
        return new RecordingGraphics2D(this);
    }

    @Override
    public Color getColor() {
        return paint instanceof Color c ? c : Color.BLACK;
    }

    @Override
    public void setColor(Color c) {
        if (c != null) {
            paint = c;
        }
    }

    @Override
    public void setPaintMode() {
        composite = AlphaComposite.SrcOver;
    }

    @Override
    public void setXORMode(Color c1) {
        throw new UnsupportedOperationException("not used by the ocean renderer");
    }

    @Override
    public Font getFont() {
        return font;
    }

    @Override
    public void setFont(Font f) {
        if (f != null) {
            font = f;
        }
    }

    /** Measures text with a scratch Java2D context set to this one's scale and hints; see {@link #getFontRenderContext()}. */
    @Override
    public FontMetrics getFontMetrics(Font f) {
        Graphics2D metrics = recorder.metrics;
        metrics.setTransform(withoutTranslation());
        metrics.setRenderingHints(hints);
        return metrics.getFontMetrics(f);
    }

    @Override
    public Rectangle getClipBounds() {
        return null;
    }

    @Override
    public void clipRect(int x, int y, int width, int height) {
        throw new UnsupportedOperationException("clipping is not used by the ocean renderer");
    }

    @Override
    public void setClip(int x, int y, int width, int height) {
    }

    @Override
    public Shape getClip() {
        return null;
    }

    @Override
    public void setClip(Shape clip) {
    }

    @Override
    public void copyArea(int x, int y, int width, int height, int dx, int dy) {
        throw new UnsupportedOperationException("not used by the ocean renderer");
    }

    @Override
    public void drawLine(int x1, int y1, int x2, int y2) {
        draw(new Line2D.Double(x1, y1, x2, y2));
    }

    @Override
    public void fillRect(int x, int y, int width, int height) {
        fill(new Rectangle2D.Double(x, y, width, height));
    }

    @Override
    public void clearRect(int x, int y, int width, int height) {
        Paint saved = paint;
        paint = background;
        fillRect(x, y, width, height);
        paint = saved;
    }

    @Override
    public void drawRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
        draw(new RoundRectangle2D.Double(x, y, width, height, arcWidth, arcHeight));
    }

    @Override
    public void fillRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
        fill(new RoundRectangle2D.Double(x, y, width, height, arcWidth, arcHeight));
    }

    @Override
    public void drawOval(int x, int y, int width, int height) {
        draw(new Ellipse2D.Double(x, y, width, height));
    }

    @Override
    public void fillOval(int x, int y, int width, int height) {
        fill(new Ellipse2D.Double(x, y, width, height));
    }

    @Override
    public void drawArc(int x, int y, int width, int height, int startAngle, int arcAngle) {
        draw(new Arc2D.Double(x, y, width, height, startAngle, arcAngle, Arc2D.OPEN));
    }

    @Override
    public void fillArc(int x, int y, int width, int height, int startAngle, int arcAngle) {
        fill(new Arc2D.Double(x, y, width, height, startAngle, arcAngle, Arc2D.PIE));
    }

    @Override
    public void drawPolyline(int[] xPoints, int[] yPoints, int nPoints) {
        Path2D.Double p = new Path2D.Double();
        for (int i = 0; i < nPoints; i++) {
            if (i == 0) {
                p.moveTo(xPoints[i], yPoints[i]);
            } else {
                p.lineTo(xPoints[i], yPoints[i]);
            }
        }
        draw(p);
    }

    @Override
    public void drawPolygon(int[] xPoints, int[] yPoints, int nPoints) {
        draw(new Polygon(xPoints, yPoints, nPoints));
    }

    @Override
    public void fillPolygon(int[] xPoints, int[] yPoints, int nPoints) {
        fill(new Polygon(xPoints, yPoints, nPoints));
    }

    @Override
    public void dispose() {
    }
}
