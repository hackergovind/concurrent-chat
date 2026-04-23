package com.chat.server;

import com.chat.protocol.ChatMessage;
import com.chat.server.logging.ChatLogger;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Central hub for broadcasting messages to all registered observers.
 *
 * <p>Implements the <b>Observer Pattern</b>: acts as the Subject that
 * notifies all registered {@link MessageObserver} instances when a
 * new message arrives. Failed deliveries are logged and the observer
 * is flagged for removal — the server never blocks on a slow client.
 *
 * <p>Thread-safety is guaranteed via {@link CopyOnWriteArrayList} for
 * the observer list (reads vastly outnumber writes in a chat system).
 */
public final class MessageBroadcaster {

    private static final ChatLogger LOG = ChatLogger.of(MessageBroadcaster.class);

    private final CopyOnWriteArrayList<MessageObserver> observers = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<MessageObserver, String> observerNames = new ConcurrentHashMap<>();

    /**
     * Registers an observer to receive broadcast messages.
     *
     * @param observer the observer to add
     * @param name     a human-readable identifier (e.g., username) for logging
     */
    public void subscribe(MessageObserver observer, String name) {
        observers.add(observer);
        observerNames.put(observer, name);
        LOG.info("Observer subscribed: %s (total: %d)", name, observers.size());
    }

    /**
     * Removes an observer from the broadcast list.
     *
     * @param observer the observer to remove
     */
    public void unsubscribe(MessageObserver observer) {
        String name = observerNames.remove(observer);
        observers.remove(observer);
        LOG.info("Observer unsubscribed: %s (total: %d)",
                name != null ? name : "unknown", observers.size());
    }

    /**
     * Broadcasts a message to all registered observers.
     *
     * <p>If delivery to an observer fails, a WARN is logged and the
     * observer is scheduled for removal. This provides graceful
     * degradation — one slow/dead client never blocks the rest.
     *
     * @param message the message to broadcast
     */
    public void broadcast(ChatMessage message) {
        for (MessageObserver observer : observers) {
            try {
                observer.onMessage(message);
            } catch (Exception e) {
                String name = observerNames.getOrDefault(observer, "unknown");
                LOG.warn("Failed to deliver message to observer '%s': %s", name, e.getMessage());
                // Schedule removal — don't modify during iteration
                unsubscribe(observer);
            }
        }
    }

    /**
     * Broadcasts a message to all observers except the specified sender.
     *
     * @param message the message to broadcast
     * @param exclude the observer to skip (typically the message sender)
     */
    public void broadcastExcept(ChatMessage message, MessageObserver exclude) {
        for (MessageObserver observer : observers) {
            if (observer == exclude) continue;
            try {
                observer.onMessage(message);
            } catch (Exception e) {
                String name = observerNames.getOrDefault(observer, "unknown");
                LOG.warn("Failed to deliver message to observer '%s': %s", name, e.getMessage());
                unsubscribe(observer);
            }
        }
    }

    /**
     * Returns the number of currently active observers.
     */
    public int observerCount() {
        return observers.size();
    }
}
