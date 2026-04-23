package com.chat.server;

import com.chat.protocol.ChatMessage;
import com.chat.server.logging.ChatLogger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry of active client sessions.
 *
 * <p>Acts as the <b>Observer Subject</b> in the Observer Pattern by
 * delegating broadcasts to {@link MessageBroadcaster}. Uses
 * {@link ConcurrentHashMap} for O(1) lookups and lock-free reads,
 * enabling high-throughput concurrent access without heavy locking.
 *
 * <p>Key responsibilities:
 * <ul>
 *   <li>Register/unregister users atomically</li>
 *   <li>Provide O(1) direct lookup for private messaging</li>
 *   <li>Delegate broadcasts to the {@link MessageBroadcaster}</li>
 *   <li>Support bulk shutdown for graceful termination</li>
 * </ul>
 */
public final class SessionManager {

    private static final ChatLogger LOG = ChatLogger.of(SessionManager.class);

    /**
     * Active user sessions: username → handler.
     * ConcurrentHashMap guarantees:
     * - Lock-free reads (get, containsKey)
     * - Segment-level locking on writes (put, remove)
     * - No ConcurrentModificationException during iteration
     */
    private final ConcurrentHashMap<String, ClientHandler> sessions = new ConcurrentHashMap<>();

    private final MessageBroadcaster broadcaster = new MessageBroadcaster();

    /**
     * Attempts to register a new user session.
     *
     * <p>Uses {@code putIfAbsent} for atomic check-and-insert,
     * preventing race conditions where two clients claim the same username.
     *
     * @param username the desired username
     * @param handler  the client handler for this session
     * @return {@code true} if registration succeeded, {@code false} if the name is taken
     */
    public boolean register(String username, ClientHandler handler) {
        ClientHandler existing = sessions.putIfAbsent(username, handler);
        if (existing != null) {
            LOG.warn("Registration rejected: username '%s' already in use", username);
            return false;
        }

        broadcaster.subscribe(handler, username);
        LOG.info("User registered: '%s' (active: %d)", username, sessions.size());
        return true;
    }

    /**
     * Removes a user session and unsubscribes from broadcasts.
     *
     * @param username the username to remove
     */
    public void unregister(String username) {
        ClientHandler handler = sessions.remove(username);
        if (handler != null) {
            broadcaster.unsubscribe(handler);
            LOG.info("User unregistered: '%s' (active: %d)", username, sessions.size());
        }
    }

    /**
     * Retrieves a client handler by username for O(1) direct messaging.
     *
     * @param username the target username
     * @return the handler, or {@code null} if not found
     */
    public ClientHandler getClient(String username) {
        return sessions.get(username);
    }

    /**
     * Returns a snapshot list of all currently active usernames.
     * The returned list is a safe copy — modifications won't affect the registry.
     */
    public List<String> getActiveUsers() {
        List<String> users = new ArrayList<>(sessions.keySet());
        Collections.sort(users);
        return users;
    }

    /**
     * Returns the number of active sessions.
     */
    public int getActiveCount() {
        return sessions.size();
    }

    /**
     * Broadcasts a message to all registered observers.
     *
     * @param message the message to broadcast
     */
    public void broadcast(ChatMessage message) {
        broadcaster.broadcast(message);
    }

    /**
     * Broadcasts a message to all except the specified handler.
     *
     * @param message the message to broadcast
     * @param exclude the handler to skip
     */
    public void broadcastExcept(ChatMessage message, MessageObserver exclude) {
        broadcaster.broadcastExcept(message, exclude);
    }

    /**
     * Notifies all connected clients and disconnects them.
     * Used during server shutdown.
     *
     * @param reason the shutdown reason to communicate
     */
    public void shutdownAll(String reason) {
        LOG.warn("Shutting down all sessions: %s", reason);
        ChatMessage shutdownMsg = ChatMessage.system("Server shutting down: " + reason);

        // Snapshot the values to avoid ConcurrentModificationException
        List<ClientHandler> handlers = new ArrayList<>(sessions.values());
        for (ClientHandler handler : handlers) {
            try {
                handler.sendMessage(shutdownMsg);
                handler.disconnect();
            } catch (Exception e) {
                LOG.error("Error disconnecting user during shutdown: %s", e.getMessage());
            }
        }
        sessions.clear();
        LOG.info("All sessions terminated.");
    }

    /**
     * Returns the underlying broadcaster for heartbeat integration.
     */
    public MessageBroadcaster getBroadcaster() {
        return broadcaster;
    }
}
