package com.chat.server;

import com.chat.protocol.ChatMessage;

/**
 * Observer interface for the message broadcasting system.
 *
 * <p>Implementations receive chat messages pushed by the
 * {@link SessionManager} (acting as the Observable/Subject).
 * This decouples message production from delivery, adhering
 * to the Open/Closed Principle.
 *
 * @see ClientHandler
 */
@FunctionalInterface
public interface MessageObserver {

    /**
     * Called when a new message is available for this observer.
     *
     * @param message the chat message to process
     */
    void onMessage(ChatMessage message);
}
