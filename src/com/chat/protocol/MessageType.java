package com.chat.protocol;

/**
 * Defines the types of messages exchanged between server and clients.
 * Each type drives routing and display logic on both ends.
 */
public enum MessageType {
    /** Standard broadcast message visible to all users. */
    CHAT,

    /** Server-generated system notification (join/leave/shutdown). */
    SYSTEM,

    /** Direct message routed to a single target user. */
    PRIVATE,

    /** Server-initiated heartbeat probe. */
    HEARTBEAT_PING,

    /** Client response to a heartbeat probe. */
    HEARTBEAT_PONG,

    /** Error notification sent to a single client. */
    ERROR,

    /** User join announcement. */
    JOIN,

    /** User departure announcement. */
    LEAVE
}
