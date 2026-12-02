package co.edu.autonoma.ancientseas.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import co.edu.autonoma.ancientseas.TestSpecies;
import co.edu.autonoma.ancientseas.game.GameCommand;
import co.edu.autonoma.ancientseas.game.GameListener;
import co.edu.autonoma.ancientseas.game.GameMemento;
import co.edu.autonoma.ancientseas.game.GameSession;
import co.edu.autonoma.ancientseas.game.GameSettings;
import co.edu.autonoma.ancientseas.game.GameSnapshot;
import co.edu.autonoma.ancientseas.game.GameStatus;
import co.edu.autonoma.ancientseas.game.ScoreEntry;
import co.edu.autonoma.ancientseas.persistence.SpeciesCsv;
import co.edu.autonoma.ancientseas.web.RemoteGameControl;
import co.edu.autonoma.ancientseas.web.WireCodec;
import co.edu.autonoma.ancientseas.web.WorkerCanvas;
import co.edu.autonoma.ancientseas.web.WorkerChannel;
import co.edu.autonoma.ancientseas.web.WorkerLink;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class WorkerProtocolTest {

    private static class Pipe {
        final BlockingQueue<String> toWorker = new LinkedBlockingQueue<>();
        final BlockingQueue<String> toPage = new LinkedBlockingQueue<>();

        WorkerLink page() {
            return new WorkerLink() {
                @Override
                public void post(String line) {
                    toWorker.add(line);
                }

                @Override
                public String poll() {
                    return toPage.poll();
                }
            };
        }

        WorkerLink worker() {
            return new WorkerLink() {
                @Override
                public void post(String line) {
                    toPage.add(line);
                }

                @Override
                public String poll() {
                    return toWorker.poll();
                }
            };
        }
    }

    private final CompletableFuture<GameSnapshot> finished = new CompletableFuture<>();
    private final List<Thread> workers = new ArrayList<>();
    private final GameListener listener = new GameListener() {
        @Override
        public void onFrame(GameSnapshot snapshot) {
        }

        @Override
        public void onMessage(String message) {
        }

        @Override
        public void onFinished(GameSnapshot finalSnapshot) {
            finished.complete(finalSnapshot);
        }

        @Override
        public void onFailure(Throwable error) {
            finished.completeExceptionally(error);
        }
    };

    private RemoteGameControl startGame(Pipe pipe) throws Exception {
        Thread worker = new Thread(() -> {
            try {
                new WorkerGameHost(pipe.worker(), new QuietCanvas()).run();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "test-worker");
        worker.setDaemon(true);
        worker.start();
        workers.add(worker);
        GameSession session = GameSession.newGame(TestSpecies.catalog(), GameSettings.defaults(), new Random(9));
        RemoteGameControl game = new RemoteGameControl(new WorkerChannel(pipe.page()),
                "1.0\n" + new SpeciesCsv().toText(TestSpecies.catalog()), session, listener);
        game.send(new GameCommand.StartIfReady());
        return game;
    }

    @org.junit.jupiter.api.AfterEach
    void stopWorkers() {
        workers.forEach(Thread::interrupt);
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("condition not reached in time");
            }
            Thread.sleep(20);
        }
    }

    @Test
    void aNewGameRunsInTheWorkerAndThePageSeesItsSnapshots() throws Exception {
        RemoteGameControl game = startGame(new Pipe());

        await(() -> game.latest().status() == GameStatus.RUNNING && game.latest().elapsedSeconds() > 0.5);
        game.shutdown();
    }

    @Test
    void pauseResumeAndSaveWorkThroughTheWorker() throws Exception {
        RemoteGameControl game = startGame(new Pipe());
        await(() -> game.latest().status() == GameStatus.RUNNING);

        assertTrue(game.pauseIfRunning().get(5, TimeUnit.SECONDS));
        await(() -> game.latest().status() == GameStatus.PAUSED);
        assertFalse(game.pauseIfRunning().get(5, TimeUnit.SECONDS), "a second request must not claim the pause");
        double pausedAt = game.latest().elapsedSeconds();
        Optional<GameMemento> memento = game.memento().get(5, TimeUnit.SECONDS);
        assertTrue(memento.isPresent());
        assertEquals(pausedAt, memento.get().elapsedSeconds(), 1e-9);
        GameSession.restore(memento.get(), TestSpecies.catalog());

        game.send(new GameCommand.ResumeIfPaused());
        await(() -> game.latest().status() == GameStatus.RUNNING && game.latest().elapsedSeconds() > pausedAt);
        game.shutdown();
    }

    @Test
    void endingTheGameReportsTheFinalSnapshotAndTheScore() throws Exception {
        RemoteGameControl game = startGame(new Pipe());
        await(() -> game.latest().status() == GameStatus.RUNNING);

        game.send(new GameCommand.End());
        GameSnapshot last = finished.get(10, TimeUnit.SECONDS);
        Optional<ScoreEntry> score = game.result("Prueba", LocalDateTime.of(2026, 11, 30, 12, 0)).get(5, TimeUnit.SECONDS);

        assertTrue(last.status().isFinal());
        assertTrue(score.isPresent());
        assertEquals("Prueba", score.get().playerName());
        assertEquals(last.score(), score.get().score());
        assertTrue(game.memento().get(5, TimeUnit.SECONDS).isEmpty(), "a finished game has nothing to save");
    }

    @Test
    void messagesReachTheWorkerInTheOrderThePageSentThem() throws Exception {
        List<String> posted = Collections.synchronizedList(new ArrayList<>());
        WorkerChannel channel = new WorkerChannel(new WorkerLink() {
            @Override
            public void post(String line) {
                posted.add(line.split(" ")[0]);
            }

            @Override
            public String poll() {
                return null;
            }
        });
        String catalog = "1.0\n" + new SpeciesCsv().toText(TestSpecies.catalog());
        RemoteGameControl first = new RemoteGameControl(channel, catalog,
                GameSession.newGame(TestSpecies.catalog(), GameSettings.defaults(), new Random(1)), listener);
        first.shutdown();
        GameSession resumed = GameSession.newGame(TestSpecies.catalog(), GameSettings.defaults(), new Random(2));
        resumed.start();
        new RemoteGameControl(channel, catalog, resumed, listener);
        channel.send("RESET", "");
        channel.send("MSG", "Partida recuperada");

        await(() -> posted.size() >= 7);
        assertEquals(List.of("INIT", "NEW", "STOP", "INIT", "START", "RESET", "MSG"), posted.subList(0, 7));
    }

    @Test
    void aRestartBeforeTheFirstCheckpointStillResumesTheSavedGame() throws Exception {
        List<String> posted = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch restartHandled = new CountDownLatch(1);
        CountDownLatch outboxReleased = new CountDownLatch(1);
        AtomicBoolean outboxTimedOut = new AtomicBoolean();
        AtomicBoolean deliverRestart = new AtomicBoolean();
        AtomicBoolean restartDelivered = new AtomicBoolean();
        WorkerChannel channel = new WorkerChannel(new WorkerLink() {
            @Override
            public void post(String line) {
                if (posted.isEmpty()) {
                    try {
                        outboxTimedOut.set(!outboxReleased.await(5, TimeUnit.SECONDS));
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                posted.add(line);
            }

            @Override
            public String poll() {
                if (deliverRestart.compareAndSet(true, false)) {
                    restartDelivered.set(true);
                    return "RESTARTED 0 -";
                }
                if (restartDelivered.get()) {
                    restartHandled.countDown();
                }
                return null;
            }
        });
        GameSession resumed = GameSession.newGame(TestSpecies.catalog(), GameSettings.defaults(), new Random(3));
        resumed.start();
        RemoteGameControl game = new RemoteGameControl(channel, "1.0\n" + new SpeciesCsv().toText(TestSpecies.catalog()),
                resumed, listener);

        deliverRestart.set(true);
        assertTrue(restartHandled.await(5, TimeUnit.SECONDS));
        outboxReleased.countDown();
        await(() -> posted.size() >= 4);

        assertFalse(outboxTimedOut.get());
        assertEquals(1, game.restarts());
        assertEquals(List.of("INIT", "START", "INIT", "START"), posted.subList(0, 4).stream().map(l -> l.split(" ")[0]).toList());
        assertEquals(posted.get(1).split(" ")[2], posted.get(3).split(" ")[2]);
        game.shutdown();
    }

    @Test
    void aRestartThatOverlapsShutdownNeverStartsTheGameAfterStop() throws Exception {
        List<String> posted = Collections.synchronizedList(new ArrayList<>());
        AtomicBoolean deliverRestart = new AtomicBoolean();
        WorkerChannel channel = new WorkerChannel(new WorkerLink() {
            @Override
            public void post(String line) {
                posted.add(line.split(" ")[0]);
            }

            @Override
            public String poll() {
                return deliverRestart.compareAndSet(true, false) ? "RESTARTED 0 -" : null;
            }
        });
        CountDownLatch restartLogged = new CountDownLatch(1);
        CountDownLatch releaseRestart = new CountDownLatch(1);
        Handler pauseRestart = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getMessage().startsWith("Game worker restarted")) {
                    restartLogged.countDown();
                    try {
                        releaseRestart.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Logger log = Logger.getLogger(RemoteGameControl.class.getName());
        log.addHandler(pauseRestart);
        try {
            RemoteGameControl game = new RemoteGameControl(channel, "1.0\n" + new SpeciesCsv().toText(TestSpecies.catalog()),
                    GameSession.newGame(TestSpecies.catalog(), GameSettings.defaults(), new Random(4)), listener);
            await(() -> posted.size() == 2);
            deliverRestart.set(true);
            assertTrue(restartLogged.await(5, TimeUnit.SECONDS));

            Thread stopper = new Thread(game::shutdown, "test-shutdown");
            stopper.start();
            await(() -> stopper.getState() == Thread.State.BLOCKED || stopper.getState() == Thread.State.TERMINATED);
            releaseRestart.countDown();
            stopper.join(5000);
            await(() -> posted.size() == 5);

            assertEquals(List.of("INIT", "NEW", "INIT", "NEW", "STOP"), posted);
        } finally {
            log.removeHandler(pauseRestart);
        }
    }

    @Test
    void theResultKeepsAPlayerNameWithALineBreak() throws Exception {
        Pipe pipe = new Pipe();
        RemoteGameControl game = startGame(pipe);
        await(() -> game.latest().status() == GameStatus.RUNNING);
        game.send(new GameCommand.End());
        await(() -> game.latest().status().isFinal());

        Optional<ScoreEntry> score = game.result("Ana\nMaría", LocalDateTime.of(2026, 12, 1, 12, 0)).get(5, TimeUnit.SECONDS);

        assertEquals("Ana\nMaría", score.orElseThrow().playerName());
        game.shutdown();
    }

    @Test
    void aRestartedWorkerContinuesFromTheLastCheckpoint() throws Exception {
        Pipe pipe = new Pipe();
        RemoteGameControl game = startGame(pipe);
        await(() -> game.latest().status() == GameStatus.RUNNING && game.latest().elapsedSeconds() > 1);
        double checkpointAt = game.memento().get(5, TimeUnit.SECONDS).orElseThrow().elapsedSeconds();

        pipe.toPage.add("RESTARTED 0 -");

        await(() -> game.restarts() == 1 && game.latest().status() == GameStatus.PAUSED
                && Math.abs(game.latest().elapsedSeconds() - checkpointAt) < 1e-9);
        game.send(new GameCommand.ResumeIfPaused());
        await(() -> game.latest().elapsedSeconds() > checkpointAt + 0.2);
        game.shutdown();
    }

    @Test
    void aRestartedWorkerKeepsTheProgressOfANewGameThatWasNeverSaved() throws Exception {
        Pipe pipe = new Pipe();
        RemoteGameControl game = startGame(pipe);
        await(() -> game.latest().status() == GameStatus.RUNNING && game.latest().elapsedSeconds() > 6.5);

        pipe.toPage.add("RESTARTED 0 -");

        await(() -> game.restarts() == 1 && game.latest().status() == GameStatus.PAUSED
                && game.latest().elapsedSeconds() > 4);
        game.shutdown();
    }

    @Test
    void thePageOnlyEverShowsStatesTheWorkerPublishedInOrderAndEndsOnTheWorkersFinalState() throws Exception {
        List<String> published = Collections.synchronizedList(new ArrayList<>());
        Pipe pipe = new Pipe() {
            @Override
            WorkerLink worker() {
                WorkerLink link = super.worker();
                return new WorkerLink() {
                    @Override
                    public void post(String line) {
                        if (line.startsWith("SNAP ") || line.startsWith("FINISHED ")) {
                            published.add(line);
                        }
                        link.post(line);
                    }

                    @Override
                    public String poll() {
                        return link.poll();
                    }
                };
            }
        };
        RemoteGameControl game = startGame(pipe);
        List<GameSnapshot> seen = new ArrayList<>();
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (System.nanoTime() < until) {
            seen.add(game.latest());
            Thread.sleep(3);
        }
        game.send(new GameCommand.TogglePause());
        await(() -> game.latest().status() == GameStatus.PAUSED);
        seen.add(game.latest());
        game.send(new GameCommand.End());
        GameSnapshot last = finished.get(10, TimeUnit.SECONDS);
        seen.add(game.latest());

        List<GameSnapshot> workerStates;
        synchronized (published) {
            workerStates = published.stream().map(line -> new String(Base64.getDecoder()
                    .decode(line.split(" ", 3)[2]), StandardCharsets.UTF_8))
                    .map(WireCodec::parseSnapshot).toList();
        }
        int first = 0;
        while (first < seen.size() && !workerStates.contains(seen.get(first))) {
            GameSnapshot waiting = seen.get(first++);
            assertEquals(GameStatus.READY, waiting.status());
            assertTrue(waiting.creatures().isEmpty() && waiting.food().isEmpty(),
                    "before the worker's first state the page must not show a world of its own");
        }
        List<GameSnapshot> shown = seen.subList(first, seen.size());
        assertTrue(shown.size() > 10, "the page received the worker's states");
        for (GameSnapshot snapshot : shown) {
            assertTrue(workerStates.contains(snapshot), "the page showed a state the worker never published");
        }
        for (int k = 1; k < shown.size(); k++) {
            assertTrue(shown.get(k).elapsedSeconds() >= shown.get(k - 1).elapsedSeconds(),
                    "the page went back to an older state");
        }
        assertEquals(workerStates.get(workerStates.size() - 1), last);
        assertEquals(last, game.latest());
    }

    private static final class QuietCanvas implements WorkerCanvas {
        @Override
        public double pixelRatio() {
            return 1;
        }

        @Override
        public boolean frameWanted() {
            return false;
        }

        @Override
        public void commitFrame(double[] commands, int length, String strings, double recordMs, double simSeconds,
                int status, String appliedSeqs) {
        }

        @Override
        public void upload(int id, int[] argb, int width, int height) {
        }

        @Override
        public void release(int id) {
        }

        @Override
        public void reportScene(String json) {
        }
    }
}
