package co.edu.autonoma.ancientseas.game;

import co.edu.autonoma.ancientseas.model.Vector2;

/**
 * Everything the interface may ask a running game to do, as plain values. Keeping the set closed lets the
 * same requests run on the game thread of this program or travel to a game hosted elsewhere, such as the
 * browser worker, and be applied there in the same way.
 */
public sealed interface GameCommand {

    /**
     * Applies the command to the game; called only on the game thread.
     *
     * @param session the game to change
     */
    void applyTo(GameSession session);

    /** Starts a game that has not started yet; does nothing otherwise. */
    record StartIfReady() implements GameCommand {
        @Override
        public void applyTo(GameSession session) {
            if (session.status() == GameStatus.READY) {
                session.start();
            }
        }
    }

    /**
     * Steers the player towards a direction; {@link Vector2#ZERO} stops steering.
     *
     * @param direction the keyboard direction
     */
    record Steer(Vector2 direction) implements GameCommand {
        @Override
        public void applyTo(GameSession session) {
            session.player().steerTowards(direction);
        }
    }

    /**
     * Sends the player swimming to a point of the ocean.
     *
     * @param target the ocean point
     */
    record SwimTo(Vector2 target) implements GameCommand {
        @Override
        public void applyTo(GameSession session) {
            session.player().swimTo(target);
        }
    }

    /** Pauses a running game or resumes a paused one. */
    record TogglePause() implements GameCommand {
        @Override
        public void applyTo(GameSession session) {
            if (session.status() == GameStatus.RUNNING) {
                session.pause();
            } else if (session.status() == GameStatus.PAUSED) {
                session.resume();
            }
        }
    }

    /** Resumes a paused game; does nothing otherwise. */
    record ResumeIfPaused() implements GameCommand {
        @Override
        public void applyTo(GameSession session) {
            if (session.status() == GameStatus.PAUSED) {
                session.resume();
            }
        }
    }

    /** Ends the game early. */
    record End() implements GameCommand {
        @Override
        public void applyTo(GameSession session) {
            session.end();
        }
    }
}
