package io.github.muszkarol.recanta.sdk;

import io.github.muszkarol.recanta.sdk.model.Revocation;
import io.github.muszkarol.recanta.sdk.model.RevocationPage;
import java.lang.System.Logger.Level;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/**
 * Pulls the agent revocation list, hands each revocation to the handler and acknowledges it. The cursor moves
 * only after a revocation is acknowledged, so a failure is retried on the next poll.
 */
public final class RevocationPoller implements AutoCloseable {

    private static final System.Logger LOG = System.getLogger(RevocationPoller.class.getName());

    private final RecantaClient client;
    private final RevocationHandler handler;
    private final CursorStore cursors;
    private final Duration interval;
    private @Nullable ScheduledExecutorService scheduler;

    public RevocationPoller(RecantaClient client, RevocationHandler handler, CursorStore cursors, Duration interval) {
        this.client = client;
        this.handler = handler;
        this.cursors = cursors;
        this.interval = interval;
    }

    /** Handles everything that is pending and returns the number of acknowledged revocations. */
    public synchronized int pollOnce() {
        int acknowledged = 0;
        String cursor = cursors.load().orElse(null);
        while (true) {
            RevocationPage page = client.revocations(cursor);
            if (page.items().isEmpty()) {
                return acknowledged;
            }
            for (Revocation revocation : page.items()) {
                if (!revocation.acknowledged()) {
                    int removed;
                    try {
                        removed = handler.remove(revocation);
                    } catch (Exception e) {
                        LOG.log(Level.WARNING, "Removing revocation " + revocation.revocationId() + " failed", e);
                        return acknowledged;
                    }
                    client.acknowledge(revocation.revocationId(), removed);
                    acknowledged++;
                }
                cursor = revocation.revocationId();
                cursors.save(cursor);
            }
        }
    }

    /** Polls in the background until {@link #close()}. */
    public synchronized void start() {
        if (scheduler != null) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "recanta-revocations");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::pollSafely, 0, interval.toMillis(), TimeUnit.MILLISECONDS);
    }

    private void pollSafely() {
        try {
            pollOnce();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Polling revocations failed", e);
        }
    }

    @Override
    public synchronized void close() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }
}
