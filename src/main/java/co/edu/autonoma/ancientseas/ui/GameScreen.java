package co.edu.autonoma.ancientseas.ui;

import co.edu.autonoma.ancientseas.game.EntityView;
import co.edu.autonoma.ancientseas.game.GameCommand;
import co.edu.autonoma.ancientseas.game.GameControl;
import co.edu.autonoma.ancientseas.game.GameListener;
import co.edu.autonoma.ancientseas.game.GameSnapshot;
import co.edu.autonoma.ancientseas.game.GameStatus;
import co.edu.autonoma.ancientseas.model.Vector2;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javax.swing.AbstractAction;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

final class GameScreen extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final int FRAME_MILLIS = 16;

    private enum Direction {
        UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0);

        private final Vector2 vector;

        Direction(double x, double y) {
            this.vector = new Vector2(x, y);
        }
    }

    private final transient GameScreenActions actions;
    private final transient Map<Integer, Direction> held = new HashMap<>();
    private final JButton pauseButton = UiFactory.button("Pausa (P)", Theme.SEA);
    private final HudBar hud;
    private final transient OceanDisplay display;
    private final JComponent ocean;
    private final Timer frameTimer;
    private transient GameControl engine;
    private int generation;
    private final transient AnimationClock clock = new AnimationClock();
    private transient GameSnapshot shown;

    GameScreen(GameScreenActions actions, OceanDisplay display) {
        super(new BorderLayout());
        this.actions = actions;
        this.display = display;
        this.ocean = display.component();
        JButton save = UiFactory.button("Guardar (G)", Theme.SEA);
        JButton end = UiFactory.button("Terminar (Esc)", Theme.CORAL);
        pauseButton.addActionListener(e -> togglePause());
        save.addActionListener(e -> actions.saveRequested());
        end.addActionListener(e -> actions.endRequested());
        hud = new HudBar(pauseButton, save, end);
        hud.setName("game.hud");
        ocean.setName("game.ocean");
        add(hud, BorderLayout.NORTH);
        add(ocean, BorderLayout.CENTER);
        installKeys();
        installMouse();
        installFocusLoss();
        frameTimer = new Timer(FRAME_MILLIS, e -> refresh());
    }

    GameListener listener() {
        int owner = ++generation;
        return new GameListener() {
            @Override
            public void onFrame(GameSnapshot snapshot) {
            }

            @Override
            public void onMessage(String text) {
                SwingUtilities.invokeLater(() -> {
                    if (owner == generation) {
                        showMessage(text);
                    }
                });
            }

            @Override
            public void onFinished(GameSnapshot finalSnapshot) {
                SwingUtilities.invokeLater(() -> {
                    if (owner == generation) {
                        actions.gameFinished(finalSnapshot);
                    }
                });
            }

            @Override
            public void onFailure(Throwable error) {
                SwingUtilities.invokeLater(() -> {
                    if (owner == generation) {
                        actions.gameFailed(error);
                    }
                });
            }
        };
    }

    void attach(GameControl newEngine) {
        this.engine = newEngine;
        held.clear();
        display.reset();
        clock.reset();
        frameTimer.start();
        ocean.requestFocusInWindow();
    }

    void detach() {
        frameTimer.stop();
        engine = null;
        generation++;
    }

    void showMessage(String text) {
        display.showMessage(text);
    }

    void setReducedMotion(boolean reduced) {
        display.setReducedMotion(reduced);
    }

    void togglePause() {
        submit(new GameCommand.TogglePause());
    }

    private void submit(GameCommand command) {
        if (engine != null) {
            engine.send(command);
        }
    }

    private void refresh() {
        if (engine == null) {
            return;
        }
        double dt = clock.tick();
        GameSnapshot latest = engine.latest();
        if (latest != shown) {
            shown = latest;
            pauseButton.setText(latest.status() == GameStatus.PAUSED ? "Seguir (P)" : "Pausa (P)");
            hud.show(latest);
        }
        display.frame(latest, dt);
    }

    private void installKeys() {
        InputMap keys = ocean.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        bindDirection(keys, KeyEvent.VK_UP, Direction.UP);
        bindDirection(keys, KeyEvent.VK_W, Direction.UP);
        bindDirection(keys, KeyEvent.VK_DOWN, Direction.DOWN);
        bindDirection(keys, KeyEvent.VK_S, Direction.DOWN);
        bindDirection(keys, KeyEvent.VK_LEFT, Direction.LEFT);
        bindDirection(keys, KeyEvent.VK_A, Direction.LEFT);
        bindDirection(keys, KeyEvent.VK_RIGHT, Direction.RIGHT);
        bindDirection(keys, KeyEvent.VK_D, Direction.RIGHT);
        bind(keys, KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "pause", this::togglePause);
        bind(keys, KeyStroke.getKeyStroke(KeyEvent.VK_P, 0), "pause", this::togglePause);
        bind(keys, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "end", actions::endRequested);
        bind(keys, KeyStroke.getKeyStroke(KeyEvent.VK_G, 0), "save", actions::saveRequested);
    }

    private void bindDirection(InputMap keys, int keyCode, Direction direction) {
        String name = direction.name() + keyCode;
        bind(keys, KeyStroke.getKeyStroke(keyCode, 0, false), name + "-press", () -> {
            if (held.put(keyCode, direction) == null) {
                sendSteering();
            }
        });
        bind(keys, KeyStroke.getKeyStroke(keyCode, 0, true), name + "-release", () -> {
            if (held.remove(keyCode) != null) {
                sendSteering();
            }
        });
    }

    private void bind(InputMap keys, KeyStroke stroke, String name, Runnable action) {
        keys.put(stroke, name);
        ocean.getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private void sendSteering() {
        Vector2 direction = held.values().stream().distinct().map(d -> d.vector).reduce(Vector2.ZERO, Vector2::plus);
        submit(new GameCommand.Steer(direction));
    }

    private void installFocusLoss() {
        ocean.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                if (!held.isEmpty()) {
                    held.clear();
                    sendSteering();
                }
            }
        });
    }

    private void installMouse() {
        ocean.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                ocean.requestFocusInWindow();
                if (engine == null) {
                    return;
                }
                Vector2 point = toOcean(e.getX(), e.getY());
                if (SwingUtilities.isRightMouseButton(e)) {
                    creatureAt(point).ifPresent(view -> actions.speciesInfoRequested(view.speciesId()));
                } else {
                    submit(new GameCommand.SwimTo(point));
                }
            }
        });
    }

    private Vector2 toOcean(int x, int y) {
        GameSnapshot s = engine.latest();
        return new Vector2(x * s.width() / ocean.getWidth(), y * s.height() / ocean.getHeight());
    }

    private Optional<EntityView> creatureAt(Vector2 point) {
        return engine.latest().creatures().stream()
                .filter(v -> point.distanceTo(new Vector2(v.x(), v.y())) <= v.radius() * 1.3)
                .min(Comparator.comparingDouble(EntityView::radius));
    }
}
