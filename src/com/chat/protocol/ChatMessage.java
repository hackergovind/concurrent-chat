package com.chat.protocol;

import java.time.Instant;

/**
 * Immutable Data Transfer Object for all messages in the chat system.
 * Uses Java 17+ Record for compact, thread-safe representation.
 *
 * <p>Wire format (pipe-delimited):
 * {@code TYPE|sender|target|body|timestamp}
 *
 * @param type      the message classification
 * @param sender    username of the originator, or "SERVER" for system messages
 * @param target    target username for private messages, empty string for broadcasts
 * @param body      the message content
 * @param timestamp the instant the message was created
 */
public record ChatMessage(
        MessageType type,
        String sender,
        String target,
        String body,
        Instant timestamp
) {
    private static final String DELIMITER = "\\|";
    private static final String SEPARATOR = "|";

    /**
     * Factory method for a broadcast chat message.
     */
    public static ChatMessage chat(String sender, String body) {
        return new ChatMessage(MessageType.CHAT, sender, "", body, Instant.now());
    }

    /**
     * Factory method for a private (direct) message.
     */
    public static ChatMessage privateMsg(String sender, String target, String body) {
        return new ChatMessage(MessageType.PRIVATE, sender, target, body, Instant.now());
    }

    /**
     * Factory method for a system announcement.
     */
    public static ChatMessage system(String body) {
        return new ChatMessage(MessageType.SYSTEM, "SERVER", "", body, Instant.now());
    }

    /**
     * Factory method for an error message directed at a specific client.
     */
    public static ChatMessage error(String body) {
        return new ChatMessage(MessageType.ERROR, "SERVER", "", body, Instant.now());
    }

    /**
     * Factory method for a join notification.
     */
    public static ChatMessage join(String username) {
        return new ChatMessage(MessageType.JOIN, username, "", username + " has joined the chat.", Instant.now());
    }

    /**
     * Factory method for a leave notification.
     */
    public static ChatMessage leave(String username) {
        return new ChatMessage(MessageType.LEAVE, username, "", username + " has left the chat.", Instant.now());
    }

    /**
     * Factory method for a heartbeat ping.
     */
    public static ChatMessage heartbeatPing() {
        return new ChatMessage(MessageType.HEARTBEAT_PING, "SERVER", "", "PING", Instant.now());
    }

    /**
     * Factory method for a heartbeat pong response.
     */
    public static ChatMessage heartbeatPong(String sender) {
        return new ChatMessage(MessageType.HEARTBEAT_PONG, sender, "", "PONG", Instant.now());
    }

    // Escape sequences for wire-protocol-unsafe characters in message bodies
    private static final String PIPE_ESCAPE = "<<PIPE>>";
    private static final String NEWLINE_ESCAPE = "<<NL>>";
    private static final String CR_ESCAPE = "<<CR>>";

    /**
     * Serializes this message to the pipe-delimited wire format.
     * Pipe characters in the body are escaped to prevent protocol corruption.
     *
     * @return the serialized string representation
     */
    public String serialize() {
        String escapedBody = body
                .replace(SEPARATOR, PIPE_ESCAPE)
                .replace("\r", CR_ESCAPE)
                .replace("\n", NEWLINE_ESCAPE);
        return String.join(SEPARATOR,
                type.name(),
                sender,
                target,
                escapedBody,
                timestamp.toString()
        );
    }

    /**
     * Deserializes a pipe-delimited string into a ChatMessage.
     * Handles escaped pipe characters in the body field.
     *
     * @param raw the raw wire-format string
     * @return the deserialized ChatMessage
     * @throws IllegalArgumentException if the format is invalid
     */
    public static ChatMessage deserialize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Cannot deserialize null or blank message");
        }

        String[] parts = raw.split(DELIMITER, 5);
        if (parts.length < 5) {
            throw new IllegalArgumentException("Malformed message: expected 5 fields, got " + parts.length);
        }

        try {
            MessageType type = MessageType.valueOf(parts[0]);
            String sender = parts[1];
            String target = parts[2];
            // Unescape protocol-escaped characters in the body
            String body = parts[3]
                    .replace(NEWLINE_ESCAPE, "\n")
                    .replace(CR_ESCAPE, "\r")
                    .replace(PIPE_ESCAPE, SEPARATOR);
            Instant timestamp = Instant.parse(parts[4]);
            return new ChatMessage(type, sender, target, body, timestamp);
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to deserialize message: " + raw, e);
        }
    }

    /**
     * Returns a human-readable display string for CLI rendering.
     */
    public String toDisplayString() {
        String time = java.time.LocalTime.ofInstant(timestamp, java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"));

        return switch (type) {
            case CHAT         -> "[%s] %s: %s".formatted(time, sender, body);
            case PRIVATE       -> "[%s] [DM from %s]: %s".formatted(time, sender, body);
            case SYSTEM, JOIN, LEAVE -> "[%s] *** %s ***".formatted(time, body);
            case ERROR         -> "[%s] [ERROR] %s".formatted(time, body);
            case HEARTBEAT_PING, HEARTBEAT_PONG -> ""; // Not displayed
        };
    }
}
