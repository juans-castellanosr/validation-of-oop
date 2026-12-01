package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.catalog.SpeciesCatalog;
import co.edu.autonoma.ancientseas.game.GameControl;
import co.edu.autonoma.ancientseas.game.GameListener;
import co.edu.autonoma.ancientseas.game.GameSession;
import co.edu.autonoma.ancientseas.persistence.SpeciesCsv;
import co.edu.autonoma.ancientseas.web.RemoteGameControl;
import co.edu.autonoma.ancientseas.web.WorkerChannel;
import java.util.function.Supplier;

/** The browser edition's backend: games run in the worker, the page keeps only the Swing interface. */
final class WorkerPlayBackend implements PlayBackend {

    private final WorkerChannel channel;
    private final Supplier<SpeciesCatalog> catalog;

    WorkerPlayBackend(WorkerChannel channel, Supplier<SpeciesCatalog> catalog) {
        this.channel = channel;
        this.catalog = catalog;
    }

    @Override
    public GameControl start(GameSession session, GameListener listener) {
        String init = UiScale.factor() + "\n" + new SpeciesCsv().toText(catalog.get());
        return new RemoteGameControl(channel, init, session, listener);
    }

    @Override
    public OceanDisplay createDisplay() {
        return new RemoteOceanDisplay(channel);
    }
}
