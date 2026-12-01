package co.edu.autonoma.ancientseas.web;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The page's end of the protocol with the game worker. Every message is one line {@code TYPE SEQ PAYLOAD}
 * with a Base64 payload; requests that expect an answer get a {@code REPLY} with the same sequence number,
 * and fail after a timeout instead of waiting forever. Other messages from the worker go to the handler.
 * Messages reach the worker in the order they were sent, whichever thread sent them.
 */
public final class WorkerChannel {

    private static final Logger LOG = Logger.getLogger(WorkerChannel.class.getName());
    static final long TIMEOUT_SECONDS = 8;

    private final WorkerLink link;
    private final AtomicInteger sequence = new AtomicInteger();
    private final Map<Integer, CompletableFuture<String>> pending = new ConcurrentHashMap<>();
    private volatile BiConsumer<String, String> handler = (type, payload) -> LOG.fine(() -> "Worker " + type + ": " + payload);
    private final ExecutorService outbox = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "game-worker-outbox");
        t.setDaemon(true);
        return t;
    });

    /**
     * Opens the channel and starts reading the worker's messages on a daemon thread.
     *
     * @param link the transport
     */
    public WorkerChannel(WorkerLink link) {
        this.link = link;
        Thread reader = new Thread(this::readLoop, "game-worker-channel");
        reader.setDaemon(true);
        reader.start();
    }

    /**
     * Sets who receives the worker's unsolicited messages (snapshots, events).
     *
     * @param newHandler receives the message type and its decoded payload
     */
    public void onMessage(BiConsumer<String, String> newHandler) {
        this.handler = newHandler;
    }

    /**
     * Sends a message that needs no answer.
     *
     * @param type    the message type
     * @param payload the payload text
     */
    public void send(String type, String payload) {
        outbox.execute(() -> post(type, payload));
    }

    /**
     * Sends a message whose payload is computed on the channel's sending thread, in order with the other
     * messages. If the payload cannot be computed, nothing is sent.
     *
     * @param type    the message type
     * @param payload computes the payload text
     */
    public void send(String type, Supplier<String> payload) {
        outbox.execute(() -> {
            try {
                post(type, payload.get());
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Not sending " + type + " to the worker", e);
            }
        });
    }

    /**
     * Sends a request and returns its answer.
     *
     * @param type    the request type
     * @param payload the payload text
     * @return the answer text; fails with a timeout if the worker does not answer
     */
    public CompletableFuture<String> ask(String type, String payload) {
        int seq = sequence.incrementAndGet();
        CompletableFuture<String> answer = new CompletableFuture<>();
        pending.put(seq, answer);
        outbox.execute(() -> link.post(type + " " + seq + " " + encode(payload)));
        return answer.orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS).whenComplete((v, e) -> pending.remove(seq));
    }

    /**
     * Fails every request still waiting, for example because the worker was restarted.
     *
     * @param reason why the requests can no longer be answered
     */
    public void failPending(String reason) {
        pending.values().forEach(f -> f.completeExceptionally(new IllegalStateException(reason)));
        pending.clear();
    }

    private void readLoop() {
        while (true) {
            String line;
            while ((line = link.poll()) != null) {
                try {
                    dispatch(line);
                } catch (RuntimeException e) {
                    String failed = line;
                    LOG.log(Level.SEVERE, "Cannot handle worker message " + failed, e);
                }
            }
            try {
                Thread.sleep(8);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void post(String type, String payload) {
        link.post(type + " " + sequence.incrementAndGet() + " " + encode(payload));
    }

    void dispatch(String line) {
        String[] parts = line.split(" ", 3);
        if (parts.length < 2) {
            LOG.warning(() -> "Ignoring malformed worker message: " + line);
            return;
        }
        String payload = parts.length == 3 ? decode(parts[2]) : "";
        if ("REPLY".equals(parts[0])) {
            CompletableFuture<String> answer = pending.remove(Integer.parseInt(parts[1]));
            if (answer == null) {
                LOG.warning(() -> "Late or unknown reply " + parts[1]);
            } else {
                answer.complete(payload);
            }
            return;
        }
        handler.accept(parts[0], payload);
    }

    static String encode(String text) {
        return text.isEmpty() ? "-" : Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    static String decode(String text) {
        return "-".equals(text) ? "" : new String(Base64.getDecoder().decode(text), StandardCharsets.UTF_8);
    }
}
