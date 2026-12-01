package co.edu.autonoma.ancientseas.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RecordingGraphics2DTest {

    private final RecordingGraphics2D.Recorder recorder = new RecordingGraphics2D.Recorder();

    private void frameDrawing(BufferedImage... images) {
        recorder.begin();
        RecordingGraphics2D g = new RecordingGraphics2D(recorder, new AffineTransform());
        for (BufferedImage image : images) {
            g.drawImage(image, 0, 0, null);
        }
    }

    @Test
    void uploadsEachImageOnceWhileItKeepsBeingDrawn() {
        BufferedImage background = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        frameDrawing(background);
        assertEquals(List.of(background), recorder.takePendingUploads());
        for (int i = 0; i < 3 * RecordingGraphics2D.Recorder.RELEASE_AFTER_FRAMES; i++) {
            frameDrawing(background);
        }
        assertTrue(recorder.takePendingUploads().isEmpty());
        assertTrue(recorder.takeReleased().isEmpty());
    }

    @Test
    void releasesAnImageNoLongerDrawnAndUploadsItAgainUnderANewIdIfItReturns() {
        BufferedImage kept = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        BufferedImage evicted = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        frameDrawing(kept, evicted);
        int firstId = recorder.idOf(evicted);
        recorder.takePendingUploads();
        List<Integer> released = new ArrayList<>();
        for (int i = 0; i < RecordingGraphics2D.Recorder.RELEASE_AFTER_FRAMES + 120; i++) {
            frameDrawing(kept);
            released.addAll(recorder.takeReleased());
        }
        assertEquals(List.of(firstId), released);
        frameDrawing(kept, evicted);
        assertEquals(List.of(evicted), recorder.takePendingUploads());
        assertNotEquals(firstId, recorder.idOf(evicted));
        assertNotEquals(recorder.idOf(kept), recorder.idOf(evicted));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(doubles = {1, 1.25, 1.5, 2})
    void measuresTextExactlyAsARealGraphicsWithTheSameScaleAndHints(double scale) {
        Graphics2D real = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB).createGraphics();
        AffineTransform device = AffineTransform.getScaleInstance(scale, scale);
        device.translate(17, 9);
        real.setTransform(device);
        recorder.begin();
        RecordingGraphics2D recording = new RecordingGraphics2D(recorder, device);
        for (Graphics2D g : List.of(real, recording)) {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        }
        for (Font font : List.of(new Font(Font.SANS_SERIF, Font.PLAIN, 13),
                new Font(Font.SANS_SERIF, Font.BOLD, 20))) {
            String text = "Clic derecho  ficha del animal  G guardar";
            assertEquals(real.getFontMetrics(font).stringWidth(text), recording.getFontMetrics(font).stringWidth(text));
            assertEquals(real.getFontMetrics(font).getAscent(), recording.getFontMetrics(font).getAscent());
            assertEquals(real.getFontRenderContext(), recording.getFontRenderContext());
        }
    }
}
