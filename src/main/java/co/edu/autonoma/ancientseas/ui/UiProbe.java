package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.web.BrowserUiProbe;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Frame;
import java.awt.Point;
import java.awt.Window;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.SwingUtilities;

/**
 * Lab test hook, enabled with {@code ancientseas.testHooks=true}: publishes where each named component (or,
 * for unnamed buttons such as those of option dialogs, each button by its text) is shown, so automated tests
 * can click components by identifier (name or, for buttons, text) instead of fixed screen coordinates.
 */
public final class UiProbe {

    private UiProbe() {
    }

    /** Starts publishing the component bounds a few times per second if the test hooks are enabled. */
    public static void startIfEnabled() {
        if (!Boolean.getBoolean("ancientseas.testHooks")) {
            return;
        }
        Thread probe = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(300);
                    SwingUtilities.invokeAndWait(() -> BrowserUiProbe.publish(describe()));
                } catch (InterruptedException e) {
                    return;
                } catch (InvocationTargetException e) {
                    throw new IllegalStateException(e.getCause());
                }
            }
        }, "ui-probe");
        probe.setDaemon(true);
        probe.start();
    }

    private static String describe() {
        StringBuilder lines = new StringBuilder();
        for (Window window : Window.getWindows()) {
            if (window.isShowing()) {
                String title = window instanceof Frame f ? f.getTitle() : window instanceof Dialog d ? d.getTitle() : "";
                collect(window, window, title, lines);
            }
        }
        return lines.toString();
    }

    private static void collect(Window window, Container parent, String title, StringBuilder lines) {
        for (Component c : parent.getComponents()) {
            if (!c.isShowing()) {
                continue;
            }
            // A component may be found by its name and, if it is a button with text, also by that text: Swing names
            // the buttons of its option dialogs generically (OptionPane.button), so only their text tells them apart.
            List<String> ids = new ArrayList<>();
            if (c.getName() != null && !c.getName().startsWith("null.")) {
                ids.add(c.getName());
            }
            if (c instanceof AbstractButton b && b.getText() != null && !b.getText().isEmpty()) {
                ids.add("text:" + b.getText());
            }
            if (!ids.isEmpty()) {
                Point at = SwingUtilities.convertPoint(c, 0, 0, window);
                for (String id : ids) {
                    lines.append(title).append('\t').append(id).append('\t').append(at.x).append('\t').append(at.y)
                            .append('\t').append(c.getWidth()).append('\t').append(c.getHeight()).append('\n');
                }
            }
            if (c instanceof Container child) {
                collect(window, child, title, lines);
            }
        }
    }
}
