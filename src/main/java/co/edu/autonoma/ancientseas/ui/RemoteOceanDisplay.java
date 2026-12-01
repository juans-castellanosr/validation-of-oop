package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.game.GameSnapshot;
import co.edu.autonoma.ancientseas.web.BrowserOceanCanvas;
import co.edu.autonoma.ancientseas.web.WorkerChannel;
import java.awt.Color;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * The browser edition's ocean area: an empty Swing component that keeps receiving keyboard and mouse input,
 * with the worker's canvas laid exactly over it. Its bounds and visibility follow the component, and scene
 * requests (messages, reduced motion, reset) go to the worker, which draws the scene.
 */
final class RemoteOceanDisplay implements OceanDisplay {

    private final WorkerChannel channel;
    private final Placeholder view = new Placeholder();
    private String lastPlacement = "";

    RemoteOceanDisplay(WorkerChannel channel) {
        this.channel = channel;
        view.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                place();
            }

            @Override
            public void componentMoved(ComponentEvent e) {
                place();
            }
        });
        view.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & (HierarchyEvent.SHOWING_CHANGED | HierarchyEvent.PARENT_CHANGED)) != 0) {
                place();
            }
        });
    }

    private void place() {
        Window window = SwingUtilities.getWindowAncestor(view);
        boolean visible = view.isShowing() && window instanceof Frame;
        Point at = visible ? SwingUtilities.convertPoint(view, 0, 0, window) : new Point();
        String title = window instanceof Frame frame ? frame.getTitle() : "";
        String placement = title + at + view.getWidth() + "x" + view.getHeight() + visible;
        if (placement.equals(lastPlacement)) {
            return;
        }
        lastPlacement = placement;
        BrowserOceanCanvas.place(title, at.x, at.y, view.getWidth(), view.getHeight(), visible);
        if (visible) {
            channel.send("VIEW", view.getWidth() + " " + view.getHeight());
        }
    }

    @Override
    public JComponent component() {
        return view;
    }

    @Override
    public void reset() {
        place();
        channel.send("RESET", "");
    }

    @Override
    public void frame(GameSnapshot latest, double dt) {
        place();
    }

    @Override
    public void showMessage(String text) {
        channel.send("MSG", text);
    }

    @Override
    public void setReducedMotion(boolean reduced) {
        channel.send("MOTION", reduced ? "1" : "0");
    }

    private static final class Placeholder extends JComponent {

        private static final long serialVersionUID = 1L;

        Placeholder() {
            setFocusable(true);
        }

        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(new Color(4, 18, 40));
            g.fillRect(0, 0, getWidth(), getHeight());
        }
    }
}
