package co.edu.autonoma.ancientseas.web;

import co.edu.autonoma.ancientseas.catalog.BodyShape;
import co.edu.autonoma.ancientseas.game.Difficulty;
import co.edu.autonoma.ancientseas.game.EntityView;
import co.edu.autonoma.ancientseas.game.EventFrequency;
import co.edu.autonoma.ancientseas.game.GameCommand;
import co.edu.autonoma.ancientseas.game.GameSettings;
import co.edu.autonoma.ancientseas.game.InterfaceSize;
import co.edu.autonoma.ancientseas.game.GameSnapshot;
import co.edu.autonoma.ancientseas.game.GameStatus;
import co.edu.autonoma.ancientseas.model.GrowthStage;
import co.edu.autonoma.ancientseas.game.ScoreEntry;
import co.edu.autonoma.ancientseas.model.Vector2;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Text forms of the values that cross between the page and the worker that runs the game. Numbers use
 * {@link Double#toString(double)}, which reads back exactly, and names are URL-encoded so no value can
 * break the space-separated layout.
 */
public final class WireCodec {

    private WireCodec() {
    }

    /**
     * Encodes a snapshot.
     *
     * @param s the snapshot
     * @return its text form
     */
    public static String snapshot(GameSnapshot s) {
        StringBuilder b = new StringBuilder(4096);
        put(b, s.status().name()).put(b, s.elapsedSeconds()).put(b, s.score()).put(b, s.health()).put(b, s.oxygen())
                .put(b, s.growth()).put(b, s.stage().name()).put(b, s.width()).put(b, s.height())
                .put(b, s.cold() ? 1 : 0).put(b, s.current().x()).put(b, s.current().y()).put(b, s.creatures().size());
        Writer w = new Writer();
        for (EntityView v : s.creatures()) {
            w.put(b, v.id()).put(b, text(v.speciesId())).put(b, v.shape().name()).put(b, v.x()).put(b, v.y())
                    .put(b, v.radius()).put(b, v.facingLeft() ? 1 : 0).put(b, v.player() ? 1 : 0)
                    .put(b, v.hunting() ? 1 : 0).put(b, v.recovering() ? 1 : 0).put(b, v.vx()).put(b, v.vy());
        }
        w.put(b, s.food().size());
        for (Vector2 f : s.food()) {
            w.put(b, f.x()).put(b, f.y());
        }
        w.put(b, s.populations().size());
        s.populations().forEach((species, count) -> w.put(b, text(species)).put(b, count));
        return b.toString().trim();
    }

    /**
     * Decodes a snapshot produced by {@link #snapshot(GameSnapshot)}.
     *
     * @param text the text form
     * @return the snapshot
     * @throws IllegalArgumentException if the text is malformed
     */
    public static GameSnapshot parseSnapshot(String text) {
        Reader r = new Reader(text);
        GameStatus status = GameStatus.valueOf(r.word());
        double elapsed = r.number();
        int score = r.integer();
        double health = r.number();
        double oxygen = r.number();
        double growth = r.number();
        GrowthStage stage = GrowthStage.valueOf(r.word());
        double width = r.number();
        double height = r.number();
        boolean cold = r.integer() == 1;
        Vector2 current = new Vector2(r.number(), r.number());
        int creatureCount = r.integer();
        List<EntityView> creatures = new ArrayList<>(creatureCount);
        for (int i = 0; i < creatureCount; i++) {
            creatures.add(new EntityView(r.longValue(), r.text(), BodyShape.valueOf(r.word()), r.number(), r.number(),
                    r.number(), r.integer() == 1, r.integer() == 1, r.integer() == 1, r.integer() == 1, r.number(),
                    r.number()));
        }
        int foodCount = r.integer();
        List<Vector2> food = new ArrayList<>(foodCount);
        for (int i = 0; i < foodCount; i++) {
            food.add(new Vector2(r.number(), r.number()));
        }
        int populationCount = r.integer();
        Map<String, Integer> populations = new HashMap<>();
        for (int i = 0; i < populationCount; i++) {
            populations.put(r.text(), r.integer());
        }
        r.end();
        return new GameSnapshot(status, elapsed, score, health, oxygen, growth, stage, width, height, creatures, food,
                current, cold, populations);
    }

    /**
     * Encodes a score entry.
     *
     * @param e the entry
     * @return its text form
     */
    public static String score(ScoreEntry e) {
        StringBuilder b = new StringBuilder();
        new Writer().put(b, text(e.playerName())).put(b, e.score()).put(b, e.stage().name()).put(b, e.outcome().name())
                .put(b, e.durationSeconds()).put(b, e.difficulty().name()).put(b, e.playedAt().toString());
        return b.toString().trim();
    }

    /**
     * Decodes a score entry produced by {@link #score(ScoreEntry)}.
     *
     * @param text the text form
     * @return the entry
     */
    public static ScoreEntry parseScore(String text) {
        Reader r = new Reader(text);
        ScoreEntry e = new ScoreEntry(r.text(), r.integer(), GrowthStage.valueOf(r.word()), GameStatus.valueOf(r.word()),
                r.number(), Difficulty.valueOf(r.word()), LocalDateTime.parse(r.word()));
        r.end();
        return e;
    }

    /**
     * Encodes game settings.
     *
     * @param s the settings
     * @return their text form
     */
    public static String settings(GameSettings s) {
        StringBuilder b = new StringBuilder();
        new Writer().put(b, s.difficulty().name()).put(b, s.creatureCount()).put(b, s.eventFrequency().name())
                .put(b, text(s.playerName())).put(b, s.reducedMotion() ? 1 : 0).put(b, s.interfaceSize().name());
        return b.toString().trim();
    }

    /**
     * Decodes settings produced by {@link #settings(GameSettings)}.
     *
     * @param text the text form
     * @return the settings
     */
    public static GameSettings parseSettings(String text) {
        Reader r = new Reader(text);
        GameSettings s = new GameSettings(Difficulty.valueOf(r.word()), r.integer(), EventFrequency.valueOf(r.word()),
                r.text(), r.integer() == 1, InterfaceSize.valueOf(r.word()));
        r.end();
        return s;
    }

    /**
     * Encodes a command.
     *
     * @param c the command
     * @return its text form
     */
    public static String command(GameCommand c) {
        if (c instanceof GameCommand.Steer s) {
            return "STEER " + s.direction().x() + " " + s.direction().y();
        }
        if (c instanceof GameCommand.SwimTo s) {
            return "SWIM " + s.target().x() + " " + s.target().y();
        }
        if (c instanceof GameCommand.StartIfReady) {
            return "START";
        }
        if (c instanceof GameCommand.TogglePause) {
            return "TOGGLE";
        }
        if (c instanceof GameCommand.ResumeIfPaused) {
            return "RESUME";
        }
        if (c instanceof GameCommand.End) {
            return "END";
        }
        throw new IllegalArgumentException("Unknown command " + c);
    }

    /**
     * Decodes a command produced by {@link #command(GameCommand)}.
     *
     * @param text the text form
     * @return the command
     * @throws IllegalArgumentException if the text is not a known command
     */
    public static GameCommand parseCommand(String text) {
        Reader r = new Reader(text);
        GameCommand c = switch (r.word()) {
            case "START" -> new GameCommand.StartIfReady();
            case "STEER" -> new GameCommand.Steer(new Vector2(r.number(), r.number()));
            case "SWIM" -> new GameCommand.SwimTo(new Vector2(r.number(), r.number()));
            case "TOGGLE" -> new GameCommand.TogglePause();
            case "RESUME" -> new GameCommand.ResumeIfPaused();
            case "END" -> new GameCommand.End();
            default -> throw new IllegalArgumentException("Unknown command: " + text);
        };
        r.end();
        return c;
    }

    // An empty string would be an empty word, which the space-separated format cannot hold. URLEncoder always
    // encodes '~', so no encoded text is ever this marker.
    private static final String EMPTY_TEXT = "~";

    private static String text(String s) {
        return s.isEmpty() ? EMPTY_TEXT : URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static Writer put(StringBuilder b, Object value) {
        return new Writer().put(b, value);
    }

    private static final class Writer {
        Writer put(StringBuilder b, Object value) {
            b.append(value).append(' ');
            return this;
        }
    }

    private static final class Reader {
        private final String[] words;
        private int next;

        Reader(String text) {
            this.words = text.isBlank() ? new String[0] : text.trim().split(" ");
        }

        String word() {
            if (next >= words.length) {
                throw new IllegalArgumentException("Message ends too early");
            }
            return words[next++];
        }

        String text() {
            String word = word();
            return word.equals(EMPTY_TEXT) ? "" : URLDecoder.decode(word, StandardCharsets.UTF_8);
        }

        double number() {
            return Double.parseDouble(word());
        }

        int integer() {
            return Integer.parseInt(word());
        }

        long longValue() {
            return Long.parseLong(word());
        }

        void end() {
            if (next != words.length) {
                throw new IllegalArgumentException("Unexpected data after position " + next);
            }
        }
    }
}
