package co.edu.autonoma.ancientseas.game;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * The interface's handle on the one running game, wherever that game is simulated: on a thread of this
 * program ({@link LocalGameControl}) or in another runtime such as the browser worker. The game's owner is
 * the only authority on its state; the interface sends commands, asks questions and reads the latest picture.
 */
public interface GameControl {

    /**
     * Queues a command; it is applied on the game thread before the next step.
     *
     * @param command what to do
     */
    void send(GameCommand command);

    /**
     * Pauses the game if it is running.
     *
     * @return whether this request paused it, so that only its caller resumes it
     */
    CompletableFuture<Boolean> pauseIfRunning();

    /**
     * Captures the state needed to continue the game later.
     *
     * @return the state, or empty if the game is already over
     */
    CompletableFuture<Optional<GameMemento>> memento();

    /**
     * Returns the score entry of a finished game.
     *
     * @param playerName the name to record
     * @param playedAt   when the game was played
     * @return the entry, or empty if the game has not finished
     */
    CompletableFuture<Optional<ScoreEntry>> result(String playerName, LocalDateTime playedAt);

    /**
     * Returns the latest picture of the game; safe to call from any thread.
     *
     * @return the snapshot
     */
    GameSnapshot latest();

    /**
     * Stops the game.
     *
     * @throws InterruptedException if interrupted while waiting for the game thread
     */
    void shutdown() throws InterruptedException;
}
