package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.catalog.SpeciesCatalog;
import co.edu.autonoma.ancientseas.error.CatalogFormatException;
import co.edu.autonoma.ancientseas.game.GameListener;
import co.edu.autonoma.ancientseas.game.GameMemento;
import co.edu.autonoma.ancientseas.game.GameSession;
import co.edu.autonoma.ancientseas.game.GameSettings;
import co.edu.autonoma.ancientseas.game.GameSnapshot;
import co.edu.autonoma.ancientseas.game.LocalGameControl;
import co.edu.autonoma.ancientseas.persistence.SaveGameXml;
import co.edu.autonoma.ancientseas.persistence.SpeciesCsv;
import co.edu.autonoma.ancientseas.web.BrowserWorkerCanvas;
import co.edu.autonoma.ancientseas.web.BrowserWorkerLink;
import co.edu.autonoma.ancientseas.web.RecordingGraphics2D;
import co.edu.autonoma.ancientseas.web.WireCodec;
import co.edu.autonoma.ancientseas.web.WorkerCanvas;
import co.edu.autonoma.ancientseas.web.WorkerLink;
import java.awt.Image;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The browser worker's program: it alone owns the running game, steps it with the same engine as the desktop,
 * draws the same {@link OceanScene} into a command recording that its JavaScript replays on the canvas, and
 * answers the page through the line protocol. It never reads or writes the player's data folder: saves, scores
 * and settings stay with the page, and the worker's JVM keeps its own home and temporary folders.
 */
public final class WorkerGameHost {

    private static final long SNAPSHOT_NANOS = 66_000_000L;

    private final WorkerCanvas canvas;
    private boolean reducedMotion;
    private GameSettings sceneSettings;

    private final WorkerLink link;
    private final OceanScene scene = new OceanScene(true);
    private final Queue<String> engineMessages = new ConcurrentLinkedQueue<>();
    private final ArrayDeque<String> early = new ArrayDeque<>();
    private final RecordingGraphics2D.Recorder recorder = new RecordingGraphics2D.Recorder();
    private final AnimationClock clock = new AnimationClock();
    private SpeciesCatalog catalog = new SpeciesCatalog();
    private LocalGameControl control;
    private final Queue<AppliedCommand> applied = new ConcurrentLinkedQueue<>();
    private int width;
    private int height;
    private long lastSnapshot;
    private boolean firstFrame;

    WorkerGameHost(WorkerLink link, WorkerCanvas canvas) {
        this.link = link;
        this.canvas = canvas;
    }

    /**
     * Runs the worker until the page closes it.
     *
     * @param args ignored
     * @throws InterruptedException if the frame loop is interrupted
     */
    public static void main(String[] args) throws InterruptedException {
        new WorkerGameHost(new BrowserWorkerLink(), new BrowserWorkerCanvas()).run();
    }

    void run() throws InterruptedException {
        reply("LOG", 0, "worker ready; tmpdir=" + System.getProperty("java.io.tmpdir"));
        warmUp();
        long lastFrame = 0;
        while (true) {
            String line;
            while ((line = early.poll()) != null || (line = link.poll()) != null) {
                handle(line);
            }
            String message;
            while ((message = engineMessages.poll()) != null) {
                scene.showMessage(message);
            }
            if (control != null && width > 0 && canvas.frameWanted()) {
                frame();
            }
            if (control != null) {
                publishSnapshot();
            }
            long sleep = 4_000_000L - (System.nanoTime() - lastFrame);
            if (sleep > 1_000_000L) {
                Thread.sleep(sleep / 1_000_000L);
            }
            lastFrame = System.nanoTime();
        }
    }

    private void frame() {
        GameSnapshot latest = control.latest();
        scene.advance(latest, clock.tick());
        double dpr = canvas.pixelRatio();
        long t0 = System.nanoTime();
        recorder.begin();
        scene.paint(new RecordingGraphics2D(recorder, AffineTransform.getScaleInstance(dpr, dpr)), width, height,
                latest);
        for (Image image : recorder.takePendingUploads()) {
            BufferedImage b = (BufferedImage) image;
            canvas.upload(recorder.idOf(image), b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth()),
                    b.getWidth(), b.getHeight());
        }
        recorder.takeReleased().forEach(canvas::release);
        StringBuilder reflected = new StringBuilder();
        for (Iterator<AppliedCommand> it = applied.iterator(); it.hasNext();) {
            AppliedCommand command = it.next();
            if (command.before() != latest) {
                reflected.append(reflected.isEmpty() ? "" : ",").append(command.seq());
                it.remove();
            }
        }
        double recordMs = (System.nanoTime() - t0) / 1e6;
        if (firstFrame) {
            firstFrame = false;
            reply("LOG", 0, String.format("first frame recorded in %.0f ms", recordMs));
        }
        canvas.commitFrame(recorder.commands(), recorder.commandLength(), recorder.texts(), recordMs,
                latest.elapsedSeconds(), latest.status().ordinal(), reflected.toString());
    }

    private void publishSnapshot() {
        long now = System.nanoTime();
        if (now - lastSnapshot >= SNAPSHOT_NANOS) {
            lastSnapshot = now;
            reply("SNAP", 0, WireCodec.snapshot(control.latest()));
        }
    }

    private void handle(String line) {
        String[] parts = line.split(" ", 3);
        int seq = Integer.parseInt(parts[1]);
        String payload = parts.length == 3 && !"-".equals(parts[2])
                ? new String(Base64.getDecoder().decode(parts[2]), StandardCharsets.UTF_8) : "";
        try {
            if (control == null && List.of("CMD", "PAUSE_Q", "MEMENTO_Q", "RESULT_Q").contains(parts[0])) {
                reply("LOG", 0, parts[0] + " " + seq + " arrived with no game running; ignored");
                if (!"CMD".equals(parts[0])) {
                    reply("REPLY", seq, "PAUSE_Q".equals(parts[0]) ? "0" : "");
                }
                return;
            }
            switch (parts[0]) {
                case "INIT" -> {
                    double scale = Double.parseDouble(payload.substring(0, payload.indexOf('\n')));
                    if (UiScale.factor() != scale) {
                        UiScale.apply(scale);
                    }
                    catalog = new SpeciesCsv().parse(payload.substring(payload.indexOf('\n') + 1), "page catalog").value();
                }
                case "START" -> start(payload);
                case "NEW" -> startNew(payload);
                case "CMD" -> command(seq, payload);
                case "PAUSE_Q" -> control.pauseIfRunning().thenAccept(paused -> reply("REPLY", seq, paused ? "1" : "0"));
                case "MEMENTO_Q" -> control.memento().thenAccept(m -> reply("REPLY", seq, m.map(this::xml).orElse("")));
                case "RESULT_Q" -> {
                    int cut = payload.lastIndexOf('\n');
                    control.result(payload.substring(0, cut), LocalDateTime.parse(payload.substring(cut + 1)))
                            .thenAccept(r -> reply("REPLY", seq, r.map(WireCodec::score).orElse("")));
                }
                case "MSG" -> scene.showMessage(payload);
                case "MOTION" -> {
                    reducedMotion = "1".equals(payload);
                    scene.setReducedMotion(reducedMotion);
                    reportScene();
                }
                case "RESET" -> scene.reset();
                case "VIEW" -> {
                    String[] size = payload.split(" ");
                    width = Integer.parseInt(size[0]);
                    height = Integer.parseInt(size[1]);
                    reportScene();
                }
                case "STOP" -> stop();
                default -> reply("LOG", 0, "unknown message " + parts[0]);
            }
        } catch (Exception e) {
            reply("FAILURE", 0, parts[0] + ": " + e);
        }
    }

    /**
     * Exercises the hand-off path once while the worker has nothing else to do, so the first real game does
     * not pay for loading and compiling the XML, restore and drawing code. Uses the catalog bundled in the
     * JAR and keeps nothing. The steps run in the order the first frame needs them; messages that only
     * configure the worker are handled between steps, and a game hand-off stops the warm-up so an early
     * «Jugar» or a restart after a failure is served at once (whatever was not warmed loads on first use).
     */
    private void warmUp() {
        long t0 = System.nanoTime();
        StringBuilder steps = new StringBuilder();
        WarmUp warm = new WarmUp();
        for (Runnable step : warm.steps()) {
            if (gameHandedOver()) {
                reply("LOG", 0, String.format("worker warm-up stopped after %.0f ms by a game hand-off (steps ms: %s)",
                        (System.nanoTime() - t0) / 1e6, steps));
                return;
            }
            long s0 = System.nanoTime();
            try {
                step.run();
            } catch (RuntimeException e) {
                reply("LOG", 0, "worker warm-up skipped: " + e);
                return;
            }
            steps.append(String.format("%.0f ", (System.nanoTime() - s0) / 1e6));
        }
        reply("LOG", 0, String.format("worker warm-up done in %.0f ms (steps ms: %s)", (System.nanoTime() - t0) / 1e6,
                steps.toString().trim()));
    }

    private boolean gameHandedOver() {
        String line;
        while (early.isEmpty() && (line = link.poll()) != null) {
            if (line.startsWith("NEW ") || line.startsWith("START ")) {
                early.add(line);
            } else {
                handle(line);
            }
        }
        return !early.isEmpty();
    }

    /** The warm-up's steps; each loads and compiles one part of the hand-off path. */
    private static final class WarmUp {
        private SpeciesCatalog bundled;
        private GameSession sample;
        private byte[] xml;
        private GameSession restored;

        List<Runnable> steps() {
            return List.of(this::parseCatalog, this::newGame, this::paint, this::wire, this::encode, this::restore);
        }

        private void parseCatalog() {
            try (InputStream in = WorkerGameHost.class.getResourceAsStream("/data/species.csv")) {
                if (in == null) {
                    throw new IllegalStateException("bundled catalog not found");
                }
                bundled = new SpeciesCsv().parse(new String(in.readAllBytes(), StandardCharsets.UTF_8),
                        "bundled catalog").value();
            } catch (IOException | CatalogFormatException e) {
                throw new IllegalStateException(e);
            }
        }

        private void newGame() {
            sample = GameSession.newGame(bundled, GameSettings.defaults(),
                    new Random(1));
        }

        private void encode() {
            try {
                xml = new SaveGameXml().toBytes(sample.toMemento());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private void restore() {
            try {
                restored = GameSession.restore(new SaveGameXml().fromBytes(xml, "warm-up"), bundled);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        private void paint() {
            OceanScene warm = new OceanScene(true);
            warm.advance(sample.snapshot(), 0);
            warm.paint(new RecordingGraphics2D(new RecordingGraphics2D.Recorder(), new AffineTransform()), 1400, 767,
                    sample.snapshot());
        }

        private void wire() {
            WireCodec.parseSnapshot(WireCodec.snapshot(sample.snapshot()));
        }
    }

    private void startNew(String settings) throws InterruptedException {
        long t0 = System.nanoTime();
        stop();
        begin(GameSession.newGame(catalog, WireCodec.parseSettings(settings), new Random()), t0);
    }

    private void start(String payload) throws Exception {
        long t0 = System.nanoTime();
        stop();
        GameMemento memento = new SaveGameXml().fromBytes(payload.getBytes(StandardCharsets.UTF_8), "page");
        begin(GameSession.restore(memento, catalog), t0);
    }

    private void begin(GameSession session, long t0) {
        scene.reset();
        clock.reset();
        firstFrame = true;
        reply("LOG", 0, String.format("START handled in %.0f ms", (System.nanoTime() - t0) / 1e6));
        sceneSettings = session.settings();
        control = new LocalGameControl(session, new GameListener() {
            @Override
            public void onFrame(GameSnapshot snapshot) {
            }

            @Override
            public void onMessage(String message) {
                engineMessages.add(message);
            }

            @Override
            public void onFinished(GameSnapshot finalSnapshot) {
                reply("FINISHED", 0, WireCodec.snapshot(finalSnapshot));
            }

            @Override
            public void onFailure(Throwable error) {
                reply("FAILURE", 0, String.valueOf(error));
            }
        });
        reportScene();
    }

    private void reportScene() {
        if (control == null || sceneSettings == null) {
            return;
        }
        GameSnapshot now = control.latest();
        canvas.reportScene(String.format(Locale.ROOT,
                "{\"worldWidth\":%.0f,\"worldHeight\":%.0f,\"creatures\":%d,\"creatureCount\":%d,"
                        + "\"difficulty\":\"%s\",\"eventFrequency\":\"%s\",\"reducedMotion\":%b,\"viewWidth\":%d,"
                        + "\"viewHeight\":%d}",
                now.width(), now.height(), now.creatures().size(), sceneSettings.creatureCount(),
                sceneSettings.difficulty(), sceneSettings.eventFrequency(), reducedMotion, width, height));
    }

    private void command(int seq, String payload) {
        LocalGameControl target = control;
        target.sendConfirmed(WireCodec.parseCommand(payload))
                .thenRun(() -> applied.add(new AppliedCommand(seq, target.latest())));
    }

    private void stop() throws InterruptedException {
        if (control != null) {
            control.shutdown();
            control = null;
        }
        // Messages the stopped game queued must not appear over the next one.
        engineMessages.clear();
        applied.clear();
    }

    /**
     * A command the game thread has applied, with the snapshot that was current when it was applied: the first
     * frame showing any other snapshot is the first to reflect the command.
     */
    private record AppliedCommand(int seq, GameSnapshot before) {
    }

    private String xml(GameMemento memento) {
        try {
            return new String(new SaveGameXml().toBytes(memento), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void reply(String type, int seq, String payload) {
        link.post(type + " " + seq + " "
                + (payload.isEmpty() ? "-" : Base64.getEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8))));
    }
}
