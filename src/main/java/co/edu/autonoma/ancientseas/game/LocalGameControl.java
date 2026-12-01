package co.edu.autonoma.ancientseas.game;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Runs the game on a {@link GameEngine} thread of this program, as the desktop edition always has. */
public final class LocalGameControl implements GameControl {

    private final GameEngine engine;

    /**
     * Starts simulating a game.
     *
     * @param session  the game, owned by this control from now on
     * @param listener receives the engine's events
     */
    public LocalGameControl(GameSession session, GameListener listener) {
        this.engine = new GameEngine(session, listener);
        engine.launch();
    }

    @Override
    public void send(GameCommand command) {
        engine.submit(command::applyTo);
    }

    /**
     * Queues a command and reports when the game thread applied it.
     *
     * @param command what to do
     * @return a future completed on the game thread right after the command is applied, before the step
     *         whose snapshot is the first to reflect it is published
     */
    public CompletableFuture<Void> sendConfirmed(GameCommand command) {
        return engine.query(s -> {
            command.applyTo(s);
            return null;
        });
    }

    @Override
    public CompletableFuture<Boolean> pauseIfRunning() {
        return engine.query(s -> {
            if (s.status() == GameStatus.RUNNING) {
                s.pause();
                return true;
            }
            return false;
        });
    }

    @Override
    public CompletableFuture<Optional<GameMemento>> memento() {
        return engine.query(s -> s.status().isFinal() ? Optional.empty() : Optional.of(s.toMemento()));
    }

    @Override
    public CompletableFuture<Optional<ScoreEntry>> result(String playerName, LocalDateTime playedAt) {
        return engine.query(s -> s.result(playerName, playedAt));
    }

    @Override
    public GameSnapshot latest() {
        return engine.latest();
    }

    @Override
    public void shutdown() throws InterruptedException {
        engine.shutdown();
    }
}
