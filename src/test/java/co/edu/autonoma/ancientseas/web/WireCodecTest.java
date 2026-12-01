package co.edu.autonoma.ancientseas.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import co.edu.autonoma.ancientseas.TestSpecies;
import co.edu.autonoma.ancientseas.game.GameCommand;
import co.edu.autonoma.ancientseas.game.GameSession;
import co.edu.autonoma.ancientseas.game.GameSettings;
import co.edu.autonoma.ancientseas.game.GameSnapshot;
import co.edu.autonoma.ancientseas.game.GameStatus;
import co.edu.autonoma.ancientseas.game.ScoreEntry;
import co.edu.autonoma.ancientseas.game.Difficulty;
import co.edu.autonoma.ancientseas.model.GrowthStage;
import co.edu.autonoma.ancientseas.model.Vector2;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class WireCodecTest {

    @Test
    void aSnapshotOfARunningGameReadsBackExactly() {
        GameSession session = GameSession.newGame(TestSpecies.catalog(), GameSettings.defaults(), new Random(3));
        session.start();
        for (int i = 0; i < 240; i++) {
            session.step(1.0 / 60);
        }
        GameSnapshot snapshot = session.snapshot();

        assertEquals(snapshot, WireCodec.parseSnapshot(WireCodec.snapshot(snapshot)));
    }

    @Test
    void aScoreEntryWithAnUnusualNameReadsBackExactly() {
        ScoreEntry entry = new ScoreEntry("Ana María  o'Neil %20 + ñ", 1234, GrowthStage.JUVENILE, GameStatus.ENDED,
                95.25, Difficulty.HARD, LocalDateTime.of(2026, 11, 30, 21, 5, 7, 123_000_000));

        assertEquals(entry, WireCodec.parseScore(WireCodec.score(entry)));
    }

    @Test
    void aScoreEntryWithAnEmptyNameReadsBackExactly() {
        ScoreEntry entry = new ScoreEntry("", 10, GrowthStage.HATCHLING, GameStatus.ENDED, 3.0, Difficulty.EASY,
                LocalDateTime.of(2026, 12, 1, 12, 0));

        assertEquals(entry, WireCodec.parseScore(WireCodec.score(entry)));
        ScoreEntry tilde = new ScoreEntry("~", 10, GrowthStage.HATCHLING, GameStatus.ENDED, 3.0, Difficulty.EASY,
                LocalDateTime.of(2026, 12, 1, 12, 0));
        assertEquals(tilde, WireCodec.parseScore(WireCodec.score(tilde)));
    }

    @Test
    void everyCommandReadsBack() {
        List<GameCommand> commands = List.of(new GameCommand.StartIfReady(), new GameCommand.Steer(new Vector2(-1, 0.5)),
                new GameCommand.SwimTo(new Vector2(812.25, 403.5)), new GameCommand.TogglePause(),
                new GameCommand.ResumeIfPaused(), new GameCommand.End());

        for (GameCommand command : commands) {
            assertEquals(command, WireCodec.parseCommand(WireCodec.command(command)));
        }
    }

    @Test
    void malformedMessagesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> WireCodec.parseCommand("JUMP"));
        assertThrows(IllegalArgumentException.class, () -> WireCodec.parseCommand("STEER 1"));
        assertThrows(IllegalArgumentException.class, () -> WireCodec.parseCommand("END extra"));
        assertThrows(IllegalArgumentException.class, () -> WireCodec.parseSnapshot("RUNNING 1.0"));
    }
}
