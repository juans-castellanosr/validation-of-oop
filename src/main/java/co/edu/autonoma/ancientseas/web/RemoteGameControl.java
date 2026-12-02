package co.edu.autonoma.ancientseas.web;

import co.edu.autonoma.ancientseas.game.GameCommand;
import co.edu.autonoma.ancientseas.game.GameControl;
import co.edu.autonoma.ancientseas.game.GameListener;
import co.edu.autonoma.ancientseas.game.GameMemento;
import co.edu.autonoma.ancientseas.game.GameSession;
import co.edu.autonoma.ancientseas.game.GameSnapshot;
import co.edu.autonoma.ancientseas.game.GameStatus;
import co.edu.autonoma.ancientseas.game.ScoreEntry;
import co.edu.autonoma.ancientseas.persistence.SaveGameXml;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The page's handle on a game simulated by the worker. The worker owns the game state; this side only sends
 * commands, asks questions and keeps the latest snapshot the worker published. It also keeps the last
 * checkpoint in memory (never on disk) so a restarted worker can continue the game from it.
 */
public final class RemoteGameControl implements GameControl {

    private static final Logger LOG = Logger.getLogger(RemoteGameControl.class.getName());
    private static final long CHECKPOINT_MILLIS = 5_000;

    private final WorkerChannel channel;
    private final String catalogCsv;
    private final GameListener listener;
    private final SaveGameXml saves = new SaveGameXml();
    private volatile GameSnapshot latest;
    private volatile String checkpoint;
    private volatile boolean stopped;
    private volatile int restarts;
    private final String newGameSettings;
    private final Object lifecycle = new Object();

    /**
     * Hands a game to the worker and starts it there.
     *
     * @param channel    the protocol channel
     * @param catalogCsv the interface scale on the first line, then the catalog the game uses as CSV
     * @param session    the game; only its initial state is sent, this side never steps it
     * @param listener   receives the game's events on the channel thread
     */
    public RemoteGameControl(WorkerChannel channel, String catalogCsv, GameSession session, GameListener listener) {
        this.channel = channel;
        this.catalogCsv = catalogCsv;
        this.listener = listener;
        this.latest = session.status() == GameStatus.READY ? awaitingWorker(session.snapshot()) : session.snapshot();
        channel.onMessage(this::handle);
        if (session.status() == GameStatus.READY) {
            newGameSettings = WireCodec.settings(session.settings());
            channel.send("INIT", catalogCsv);
            channel.send("NEW", newGameSettings);
        } else {
            GameMemento initial = session.toMemento();
            newGameSettings = null;
            channel.send("INIT", catalogCsv);
            channel.send("START", () -> {
                try {
                    checkpoint = new String(saves.toBytes(initial), StandardCharsets.UTF_8);
                    return checkpoint;
                } catch (IOException e) {
                    listener.onFailure(e);
                    throw new UncheckedIOException(e);
                }
            });
        }
        Thread keeper = new Thread(this::keepCheckpoints, "game-worker-checkpoints");
        keeper.setDaemon(true);
        keeper.start();
    }

    private static GameSnapshot awaitingWorker(GameSnapshot local) {
        return new GameSnapshot(local.status(), local.elapsedSeconds(), local.score(), local.health(), local.oxygen(),
                local.growth(), local.stage(), local.width(), local.height(), List.of(), List.of(),
                local.current(), local.cold(), Map.of());
    }

    private void handle(String type, String payload) {
        switch (type) {
            case "SNAP" -> latest = WireCodec.parseSnapshot(payload);
            case "FINISHED" -> {
                latest = WireCodec.parseSnapshot(payload);
                listener.onFinished(latest);
            }
            case "FAILURE" -> listener.onFailure(new IllegalStateException("Game worker failed: " + payload));
            case "RESTARTED" -> restartFromCheckpoint();
            case "LOG" -> LOG.fine(() -> "Worker: " + payload);
            default -> LOG.warning(() -> "Unexpected worker message " + type);
        }
    }

    private void restartFromCheckpoint() {
        channel.failPending("The game worker was restarted");
        synchronized (lifecycle) {
            if (stopped || latest.status().isFinal()) {
                return;
            }
            restarts++;
            LOG.warning("Game worker restarted; continuing the game from the last checkpoint");
            channel.send("INIT", catalogCsv);
            if (checkpoint == null && newGameSettings != null) {
                channel.send("NEW", newGameSettings);
            } else {
                channel.send("START", () -> checkpoint);
            }
        }
    }

    private void keepCheckpoints() {
        while (!stopped) {
            try {
                Thread.sleep(CHECKPOINT_MILLIS);
            } catch (InterruptedException e) {
                return;
            }
            GameStatus status = latest.status();
            if (!stopped && (status == GameStatus.RUNNING || status == GameStatus.PAUSED)) {
                channel.ask("MEMENTO_Q", "").thenAccept(xml -> {
                    if (!xml.isEmpty()) {
                        checkpoint = xml;
                    }
                }).exceptionally(e -> {
                    LOG.log(Level.FINE, "Checkpoint skipped", e);
                    return null;
                });
            }
        }
    }

    /**
     * Returns how many times the worker had to be restarted during this game.
     *
     * @return the restart count
     */
    public int restarts() {
        return restarts;
    }

    @Override
    public void send(GameCommand command) {
        if (!stopped) {
            channel.send("CMD", WireCodec.command(command));
        }
    }

    @Override
    public CompletableFuture<Boolean> pauseIfRunning() {
        return channel.ask("PAUSE_Q", "").thenApply("1"::equals);
    }

    @Override
    public CompletableFuture<Optional<GameMemento>> memento() {
        return channel.ask("MEMENTO_Q", "").thenApply(xml -> {
            if (xml.isEmpty()) {
                return Optional.empty();
            }
            checkpoint = xml;
            try {
                return Optional.of(saves.fromBytes(xml.getBytes(StandardCharsets.UTF_8), "game worker"));
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        });
    }

    @Override
    public CompletableFuture<Optional<ScoreEntry>> result(String playerName, LocalDateTime playedAt) {
        return channel.ask("RESULT_Q", playerName + "\n" + playedAt)
                .thenApply(text -> text.isEmpty() ? Optional.empty() : Optional.of(WireCodec.parseScore(text)));
    }

    @Override
    public GameSnapshot latest() {
        return latest;
    }

    @Override
    public void shutdown() {
        synchronized (lifecycle) {
            if (!stopped) {
                stopped = true;
                channel.send("STOP", "");
            }
        }
    }
}
