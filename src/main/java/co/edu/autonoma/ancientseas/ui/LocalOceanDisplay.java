package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.game.GameSnapshot;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JComponent;

/** Draws the ocean scene in a Swing component on the event dispatch thread, as the desktop edition does. */
final class LocalOceanDisplay implements OceanDisplay {

    private final OceanScene scene = new OceanScene();
    private final OceanView view = new OceanView();
    private GameSnapshot latest;

    @Override
    public JComponent component() {
        return view;
    }

    @Override
    public void reset() {
        scene.reset();
    }

    @Override
    public void frame(GameSnapshot snapshot, double dt) {
        latest = snapshot;
        scene.advance(snapshot, dt);
        view.repaint();
    }

    @Override
    public void showMessage(String text) {
        scene.showMessage(text);
    }

    @Override
    public void setReducedMotion(boolean reduced) {
        scene.setReducedMotion(reduced);
    }

    private final class OceanView extends JComponent {

        private static final long serialVersionUID = 1L;

        OceanView() {
            setFocusable(true);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                scene.paint(g, getWidth(), getHeight(), latest);
            } finally {
                g.dispose();
            }
        }
    }
}
