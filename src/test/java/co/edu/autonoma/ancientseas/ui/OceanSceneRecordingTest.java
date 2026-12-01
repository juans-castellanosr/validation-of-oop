package co.edu.autonoma.ancientseas.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import co.edu.autonoma.ancientseas.TestSpecies;
import co.edu.autonoma.ancientseas.game.GameCommand;
import co.edu.autonoma.ancientseas.game.GameSession;
import co.edu.autonoma.ancientseas.game.GameSettings;
import co.edu.autonoma.ancientseas.model.Vector2;
import co.edu.autonoma.ancientseas.web.RecordingGraphics2D;
import java.awt.geom.AffineTransform;
import java.util.Random;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The recorder supports only what the ocean scene draws; recording the whole scene in every state it can be
 * in must therefore never reach one of its unsupported operations.
 */
class OceanSceneRecordingTest {

    @ParameterizedTest
    @ValueSource(doubles = {1, 1.25, 2})
    void theWholeSceneIsRecordedInEveryState(double dpr) {
        GameSession session = GameSession.newGame(TestSpecies.catalog(), GameSettings.defaults(), new Random(11));
        OceanScene scene = new OceanScene(true);
        RecordingGraphics2D.Recorder recorder = new RecordingGraphics2D.Recorder();
        record(scene, recorder, session, dpr);
        new GameCommand.StartIfReady().applyTo(session);
        new GameCommand.Steer(new Vector2(0.8, -0.4)).applyTo(session);
        scene.showMessage("¡Creciste! Ahora eres juvenil.");
        for (int i = 0; i < 600; i++) {
            session.step(1.0 / 60);
            scene.advance(session.snapshot(), 1.0 / 60);
            if (i % 100 == 0) {
                record(scene, recorder, session, dpr);
            }
        }
        new GameCommand.TogglePause().applyTo(session);
        record(scene, recorder, session, dpr);
        scene.setReducedMotion(true);
        record(scene, recorder, session, dpr);
    }

    private static void record(OceanScene scene, RecordingGraphics2D.Recorder recorder, GameSession session, double dpr) {
        recorder.begin();
        scene.paint(new RecordingGraphics2D(recorder, AffineTransform.getScaleInstance(dpr, dpr)), 1390, 510,
                session.snapshot());
        assertTrue(recorder.commandLength() > 1000, "the frame recorded the scene");
    }
}
