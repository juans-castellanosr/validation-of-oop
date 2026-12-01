package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.game.GameControl;
import co.edu.autonoma.ancientseas.game.GameListener;
import co.edu.autonoma.ancientseas.game.GameSession;
import co.edu.autonoma.ancientseas.game.LocalGameControl;

interface PlayBackend {

    GameControl start(GameSession session, GameListener listener);

    OceanDisplay createDisplay();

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
