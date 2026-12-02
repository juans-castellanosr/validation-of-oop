package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.game.GameSnapshot;
import javax.swing.JComponent;

interface OceanDisplay {

    JComponent component();

    void reset();

    void frame(GameSnapshot latest, double dt);

    void showMessage(String text);

    void setReducedMotion(boolean reduced);
}
