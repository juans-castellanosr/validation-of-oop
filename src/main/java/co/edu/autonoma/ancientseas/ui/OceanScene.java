package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.game.GameSnapshot;
import co.edu.autonoma.ancientseas.game.GameStatus;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Everything drawn in the ocean area of a game: the ocean and its creatures, the feedback effects, the
 * message banner and the key hints. It is the one drawing stack of the game, whether the picture goes to a
 * Swing component or, in the browser, to a canvas owned by the worker that runs the game.
 */
final class OceanScene {

    private static final double MESSAGE_SECONDS = 4.0;
    private static final double FADE_SECONDS = 0.35;
    private static final int MAX_QUEUED_MESSAGES = 3;

    private final OceanRenderer renderer;

    /** Creates a scene drawn with Java2D, as on the desktop. */
    OceanScene() {
        this(false);
    }

    /**
     * Creates a scene.
     *
     * @param canvasTarget whether its frames are recorded for a browser canvas, which draws gradients natively
     */
    OceanScene(boolean canvasTarget) {
        this.renderer = new OceanRenderer(canvasTarget);
    }
    private final FeedbackEffects effects = new FeedbackEffects();
    private final Deque<String> messages = new ArrayDeque<>();
    private String message;
    private double messageAge;
    private double animationTime;
    private double frameDt;

    void reset() {
        message = null;
        messages.clear();
        effects.reset();
    }

    void showMessage(String text) {
        if (text.equals(message) || messages.contains(text)) {
            return;
        }
        if (messages.size() >= MAX_QUEUED_MESSAGES) {
            messages.pollFirst();
        }
        messages.addLast(text);
    }

    void setReducedMotion(boolean reduced) {
        renderer.setReducedMotion(reduced);
        effects.setReducedMotion(reduced);
    }

    void advance(GameSnapshot latest, double dt) {
        boolean running = latest.status() == GameStatus.RUNNING;
        if (running) {
            animationTime += dt;
        }
        effects.update(latest, running ? dt : 0);
        advanceMessages(dt);
        frameDt = running ? dt : 0;
    }

    void paint(Graphics2D g, int width, int height, GameSnapshot latest) {
        renderer.paint(g, width, height, latest, animationTime, frameDt, effects);
        paintMessage(g, width);
        paintKeyHints(g, height);
    }

    private void advanceMessages(double dt) {
        if (message != null) {
            messageAge += dt;
            if (messageAge >= MESSAGE_SECONDS) {
                message = null;
            }
        }
        if (message == null && !messages.isEmpty()) {
            message = messages.pollFirst();
            messageAge = 0;
        }
    }

    private void paintMessage(Graphics2D g, int width) {
        if (message == null) {
            return;
        }
        double fadeIn = Math.min(1, messageAge / FADE_SECONDS);
        double fadeOut = Math.min(1, (MESSAGE_SECONDS - messageAge) / FADE_SECONDS);
        float alpha = (float) Math.max(0, Math.min(fadeIn, fadeOut));
        Composite saved = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g.setFont(Theme.font(Font.BOLD, 19));
        int w = g.getFontMetrics().stringWidth(message) + Theme.px(44);
        int x = (width - w) / 2;
        g.setColor(Theme.SAND);
        g.fillRoundRect(x, Theme.px(18), w, Theme.px(42), Theme.px(38), Theme.px(38));
        g.setColor(Theme.INK);
        g.drawString(message, x + Theme.px(22), Theme.px(45));
        g.setComposite(saved);
    }

    private static void paintKeyHints(Graphics2D g, int height) {
        String[][] hints = {{"Flechas / WASD", "nadar"}, {"Clic", "ir ahí"}, {"Espacio", "pausa"},
            {"Clic derecho", "ficha del animal"}, {"G", "guardar"}};
        g.setFont(Theme.font(Font.BOLD, 14));
        FontMetrics fm = g.getFontMetrics();
        int pad = Theme.px(6);
        int total = 0;
        for (String[] hint : hints) {
            total += fm.stringWidth(hint[0]) + Theme.px(14) + Theme.px(6) + fm.stringWidth(hint[1]) + Theme.px(18);
        }
        int baseline = height - Theme.px(14);
        int top = baseline - fm.getAscent() - pad - Theme.px(4);
        g.setColor(Theme.NAVY);
        g.fillRoundRect(Theme.px(8), top, total + pad, fm.getHeight() + 2 * pad + Theme.px(4), Theme.px(14),
                Theme.px(14));
        int x = Theme.px(14);
        for (String[] hint : hints) {
            int keyWidth = fm.stringWidth(hint[0]) + Theme.px(14);
            g.setColor(Theme.SEA);
            g.fillRoundRect(x, baseline - fm.getAscent() - Theme.px(4), keyWidth, fm.getHeight() + Theme.px(4),
                    Theme.px(10), Theme.px(10));
            g.setColor(Color.WHITE);
            g.drawString(hint[0], x + Theme.px(7), baseline);
            x += keyWidth + Theme.px(6);
            g.drawString(hint[1], x, baseline);
            x += fm.stringWidth(hint[1]) + Theme.px(18);
        }
    }
}
