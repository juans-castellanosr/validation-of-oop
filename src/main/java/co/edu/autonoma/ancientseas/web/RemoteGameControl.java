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
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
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
    private final Supplier<String[]> restartMessage;
    private final ExecutorService outbound = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "game-worker-outbound");
        t.setDaemon(true);
        return t;
    });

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
            String settings = WireCodec.settings(session.settings());
            restartMessage = () -> new String[] {"NEW", settings};
            outbound.execute(() -> {
                channel.send("INIT", catalogCsv);
                channel.send("NEW", settings);
            });
        } else {
            GameMemento initial = session.toMemento();
            restartMessage = () -> new String[] {"START", checkpoint};
            outbound.execute(() -> {
                long t0 = System.nanoTime();
                try {
                    checkpoint = new String(saves.toBytes(initial), StandardCharsets.UTF_8);
                } catch (IOException e) {
                    listener.onFailure(e);
                    return;
                }
                channel.send("INIT", catalogCsv);
                channel.send("START", checkpoint);
                LOG.fine(() -> String.format("Saved game handed to the worker after %.0f ms of encoding",
                        (System.nanoTime() - t0) / 1e6));
            });
        }
        Thread keeper = new Thread(this::keepCheckpoints, "game-worker-checkpoints");
        keeper.setDaemon(true);
        keeper.start();
    }

    /**
     * The picture shown until the worker publishes its first state. A new game is created again in the worker
     * from the settings alone, so the creatures and food of this side's copy never exist there; only the
     * values every new game starts with are kept, and the world is left empty.
     */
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
        if (stopped || latest.status().isFinal()) {
            return;
        }
        restarts++;
        LOG.warning("Game worker restarted; continuing the game from the last checkpoint");
        String[] message = checkpoint != null ? new String[] {"START", checkpoint} : restartMessage.get();
        outbound.execute(() -> {
            channel.send("INIT", catalogCsv);
            channel.send(message[0], message[1]);
        });
    }

    private void keepCheckpoints() {
        while (!stopped) {
            try {
                Thread.sleep(CHECKPOINT_MILLIS);
            } catch (InterruptedException e) {
                return;
            }
            // Only a game in play has progress worth keeping; a new game gets its first checkpoint here too.
            GameStatus status = latest.status();
            if (!stopped && (status == GameStatus.RUNNING || status == GameStatus.PAUSED)) {
                ask("MEMENTO_Q", "").thenAccept(xml -> {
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
            String text = WireCodec.command(command);
            outbound.execute(() -> channel.send("CMD", text));
        }
    }

    private CompletableFuture<String> ask(String type, String payload) {
        if (outbound.isShutdown()) {
            return CompletableFuture.failedFuture(new IllegalStateException("The game was stopped"));
        }
        return CompletableFuture.supplyAsync(() -> channel.ask(type, payload), outbound).thenCompose(f -> f);
    }

    @Override
    public CompletableFuture<Boolean> pauseIfRunning() {
        return ask("PAUSE_Q", "").thenApply("1"::equals);
    }

    @Override
    public CompletableFuture<Optional<GameMemento>> memento() {
        return ask("MEMENTO_Q", "").thenApply(xml -> {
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
        return ask("RESULT_Q", playerName + "\n" + playedAt)
                .thenApply(text -> text.isEmpty() ? Optional.empty() : Optional.of(WireCodec.parseScore(text)));
    }

    @Override
    public GameSnapshot latest() {
        return latest;
    }

    @Override
    public void shutdown() {
        if (outbound.isShutdown()) {
            return;
        }
        stopped = true;
        outbound.execute(() -> channel.send("STOP", ""));
        // The queued STOP is still sent; then the thread ends instead of idling for the rest of the page.
        outbound.shutdown();
    }
}
