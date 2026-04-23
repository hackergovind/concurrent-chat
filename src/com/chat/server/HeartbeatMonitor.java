package com.chat.server;

import com.chat.protocol.ChatMessage;
import com.chat.server.logging.ChatLogger;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Periodically pings all connected clients to detect ghost connections
 * (half-open sockets where the client has silently died).
 *
 * <p>Uses a {@link ScheduledExecutorService} with {@code scheduleAtFixedRate}
 * for efficient, non-blocking scheduling. The heartbeat cycle:
 * <ol>
 *   <li>Send {@code HEARTBEAT_PING} to all clients via SessionManager</li>
 *   <li>Check each client's last pong timestamp</li>
 *   <li>If no pong within the timeout window → disconnect the ghost</li>
 * </ol>
 *
 * <p>This prevents resource leaks from accumulated dead connections
 * that would otherwise consume thread pool slots and memory.
 */
public final class HeartbeatMonitor {

    private static final ChatLogger LOG = ChatLogger.of(HeartbeatMonitor.class);

    /** How often to send heartbeat pings. */
    private static final long PING_INTERVAL_SECONDS = 30;

    /** Max time to wait for a pong before declaring a client dead. */
    private static final long PONG_TIMEOUT_SECONDS = 60;

    private final SessionManager sessionManager;
    private final ScheduledExecutorService scheduler;

    public HeartbeatMonitor(SessionManager sessionManager) {
        this.sessionManager = sessionManager;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "heartbeat-monitor");
            t.setDaemon(true); // Don't prevent JVM shutdown
            return t;
        });
    }

    /**
     * Starts the heartbeat monitoring cycle.
     */
    public void start() {
        scheduler.scheduleAtFixedRate(
                this::heartbeatCycle,
                PING_INTERVAL_SECONDS,
                PING_INTERVAL_SECONDS,
                TimeUnit.SECONDS
        );
        LOG.info("Heartbeat monitor started (interval: %ds, timeout: %ds)",
                PING_INTERVAL_SECONDS, PONG_TIMEOUT_SECONDS);
    }

    /**
     * Stops the heartbeat monitor and releases the scheduler thread.
     */
    public void stop() {
        scheduler.shutdownNow();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                LOG.warn("Heartbeat scheduler did not terminate cleanly");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        LOG.info("Heartbeat monitor stopped.");
    }

    // ── Internal ──────────────────────────────────────────────────────────

    /**
     * Single heartbeat cycle: ping all clients, prune ghosts.
     */
    private void heartbeatCycle() {
        try {
            // Send ping to all clients
            ChatMessage ping = ChatMessage.heartbeatPing();
            sessionManager.broadcast(ping);

            // Check for ghost connections
            Instant cutoff = Instant.now().minus(Duration.ofSeconds(PONG_TIMEOUT_SECONDS));
            List<String> ghosts = new ArrayList<>();

            for (String username : sessionManager.getActiveUsers()) {
                ClientHandler handler = sessionManager.getClient(username);
                if (handler == null) continue;

                if (!handler.isConnected()) {
                    ghosts.add(username);
                    continue;
                }

                if (handler.getLastHeartbeatPong().isBefore(cutoff)) {
                    LOG.warn("Ghost connection detected: '%s' (last pong: %s)",
                            username, handler.getLastHeartbeatPong());
                    ghosts.add(username);
                }
            }

            // Prune ghosts
            for (String ghost : ghosts) {
                ClientHandler handler = sessionManager.getClient(ghost);
                if (handler != null) {
                    LOG.info("Pruning ghost connection: '%s'", ghost);
                    handler.disconnect();
                    sessionManager.unregister(ghost);
                    sessionManager.broadcast(ChatMessage.leave(ghost));
                }
            }

            if (!ghosts.isEmpty()) {
                LOG.info("Heartbeat cycle: pruned %d ghost(s), %d active",
                        ghosts.size(), sessionManager.getActiveCount());
            }

        } catch (Exception e) {
            LOG.error("Error in heartbeat cycle: %s", e, e.getMessage());
        }
    }
}
