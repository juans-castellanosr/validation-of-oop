package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.game.GameControl;
import co.edu.autonoma.ancientseas.game.GameListener;
import co.edu.autonoma.ancientseas.game.GameSession;
import co.edu.autonoma.ancientseas.game.LocalGameControl;

/**
 * Decides where a game is simulated and drawn. The desktop runs both here; the browser edition hands the
 * game to a worker and keeps only the Swing interface on the page. The rest of the interface is the same.
 */
interface PlayBackend {

    /**
     * Starts simulating a game.
     *
     * @param session  the game, owned by the backend from now on
     * @param listener receives the game's events
     * @return the handle the interface uses
     */
    GameControl start(GameSession session, GameListener listener);

    /**
     * Creates the ocean display of the game screen.
     *
     * @return the display
     */
    OceanDisplay createDisplay();

    /**
     * Returns the backend of the desktop edition.
     *
     * @return a backend that runs the game on a thread of this program and draws with Java2D
     */
    static PlayBackend local() {
        return new PlayBackend() {
            @Override
            public GameControl start(GameSession session, GameListener listener) {
                return new LocalGameControl(session, listener);
            }

            @Override
            public OceanDisplay createDisplay() {
                return new LocalOceanDisplay();
            }
        };
    }
}
