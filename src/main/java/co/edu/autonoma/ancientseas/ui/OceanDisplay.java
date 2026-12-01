package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.game.GameSnapshot;
import javax.swing.JComponent;

/**
 * Where the game screen shows the ocean. The desktop draws the {@link OceanScene} in a Swing component; the
 * browser edition leaves that component empty and lets the worker that runs the game draw the same scene
 * on a canvas laid over it. Input always arrives through {@link #component()}.
 */
interface OceanDisplay {

    /**
     * Returns the Swing component that occupies the ocean area and receives keyboard and mouse input.
     *
     * @return the component
     */
    JComponent component();

    /** Clears messages and effects for a game that has just been attached. */
    void reset();

    /**
     * Advances the picture by one frame of the game screen.
     *
     * @param latest the latest game picture
     * @param dt     seconds since the previous frame
     */
    void frame(GameSnapshot latest, double dt);

    /**
     * Shows a short message over the ocean.
     *
     * @param text the message
     */
    void showMessage(String text);

    /**
     * Turns the decorative motion off or on.
     *
     * @param reduced whether motion is reduced
     */
    void setReducedMotion(boolean reduced);
}
