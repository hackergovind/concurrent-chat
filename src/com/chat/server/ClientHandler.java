package com.chat.server;

import com.chat.protocol.ChatMessage;
import com.chat.protocol.MessageType;
import com.chat.server.command.CommandDispatcher;
import com.chat.server.logging.ChatLogger;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.time.Instant;

/**
 * Encapsulates per-client state and I/O lifecycle.
 *
 * <p>Each connected client gets its own {@code ClientHandler} instance,
 * submitted to the thread pool as a {@link Runnable}. The handler:
 * <ol>
 *   <li>Negotiates a unique username on connection</li>
 *   <li>Registers in {@link SessionManager}</li>
 *   <li>Enters a read loop — delegates to {@link CommandDispatcher} or broadcasts</li>
 *   <li>Cleans up on disconnect (unregister, close socket)</li>
 * </ol>
 *
 * <p>Implements {@link MessageObserver} so the broadcaster can push
 * messages to this client. Also implements backpressure detection
 * via {@link PrintWriter#checkError()}.
 *
 * <p>Handles specific exceptions:
 * <ul>
 *   <li>{@link SocketException} — network failure / client crash</li>
 *   <li>{@link EOFException} — clean disconnect by client</li>
 *   <li>{@link SocketTimeoutException} — heartbeat timeout</li>
 * </ul>
 */
public final class ClientHandler implements Runnable, MessageObserver {

    private static final ChatLogger LOG = ChatLogger.of(ClientHandler.class);
    private static final int SOCKET_TIMEOUT_MS = 90_000; // 90 seconds for heartbeat

    private final Socket socket;
    private final SessionManager sessionManager;
    private final CommandDispatcher commandDispatcher;

    private volatile boolean connected = true;
    private volatile Instant lastHeartbeatPong = Instant.now();
    private String username;
    private PrintWriter writer;
    private BufferedReader reader;

    /**
     * Constructs a new handler for the given client socket.
     *
     * @param socket            the connected client socket
     * @param sessionManager    the session registry
     * @param commandDispatcher the command dispatcher
     */
    public ClientHandler(Socket socket, SessionManager sessionManager,
                         CommandDispatcher commandDispatcher) {
        this.socket = socket;
        this.sessionManager = sessionManager;
        this.commandDispatcher = commandDispatcher;
    }

    @Override
    public void run() {
        try (socket) { // try-with-resources: auto-closes socket
            socket.setSoTimeout(SOCKET_TIMEOUT_MS);

            reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            writer = new PrintWriter(socket.getOutputStream(), true); // auto-flush

            // ── Phase 1: Username negotiation ──────────────────────
            if (!negotiateUsername()) {
                return;
            }

            // ── Phase 2: Announce join ─────────────────────────────
            sessionManager.broadcastExcept(ChatMessage.join(username), this);
            sendMessage(ChatMessage.system(
                    "Welcome to the chat, %s! Type /help for commands.".formatted(username)));
            LOG.info("User '%s' connected from %s", username,
                    socket.getRemoteSocketAddress());

            // ── Phase 3: Message read loop ─────────────────────────
            readLoop();

        } catch (SocketException e) {
            LOG.warn("Network failure for user '%s': %s",
                    username != null ? username : "unknown", e.getMessage());
        } catch (EOFException e) {
            LOG.info("Client '%s' disconnected cleanly (EOF)",
                    username != null ? username : "unknown");
        } catch (SocketTimeoutException e) {
            LOG.warn("Socket timeout for user '%s' — possible ghost connection",
                    username != null ? username : "unknown");
        } catch (IOException e) {
            LOG.error("I/O error for user '%s': %s",
                    e, username != null ? username : "unknown", e.getMessage());
        } finally {
            cleanup();
        }
    }

    /**
     * Pushes a message to this client's output stream.
     * Implements backpressure detection via {@link PrintWriter#checkError()}.
     *
     * @param message the message to send
     */
    public void sendMessage(ChatMessage message) {
        if (!connected || writer == null) return;

        writer.println(message.serialize());

        if (writer.checkError()) {
            LOG.warn("Backpressure detected for user '%s' — output buffer error", username);
            disconnect();
        }
    }

    /**
     * Called by the Observer Pattern when a message is broadcast.
     */
    @Override
    public void onMessage(ChatMessage message) {
        sendMessage(message);
    }

    /**
     * Initiates a clean disconnect of this client.
     */
    public void disconnect() {
        connected = false;
        try {
            socket.close();
        } catch (IOException e) {
            // Intentionally swallowed — we're tearing down anyway
        }
    }

    /**
     * Records a heartbeat pong from this client.
     */
    public void recordHeartbeatPong() {
        lastHeartbeatPong = Instant.now();
    }

    /**
     * Returns the timestamp of the last heartbeat pong.
     */
    public Instant getLastHeartbeatPong() {
        return lastHeartbeatPong;
    }

    /**
     * Returns this client's username.
     */
    public String getUsername() {
        return username;
    }

    /**
     * Returns whether this client is still connected.
     */
    public boolean isConnected() {
        return connected && !socket.isClosed();
    }

    // ── Internal ──────────────────────────────────────────────────────────

    /**
     * Negotiates a unique username with the connecting client.
     * Allows up to 3 attempts before disconnecting.
     *
     * @return true if negotiation succeeded, false if the client should be dropped
     */
    private boolean negotiateUsername() throws IOException {
        int maxAttempts = 3;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            writer.println(ChatMessage.system("Enter your username:").serialize());
            String name = reader.readLine();

            if (name == null) {
                return false; // Client disconnected during negotiation
            }

            name = name.trim();

            if (name.isEmpty() || name.length() > 20) {
                writer.println(ChatMessage.error(
                        "Username must be 1-20 characters.").serialize());
                continue;
            }

            if (name.contains("|") || name.contains(" ")) {
                writer.println(ChatMessage.error(
                        "Username cannot contain '|' or spaces.").serialize());
                continue;
            }

            if (sessionManager.register(name, this)) {
                this.username = name;
                return true;
            } else {
                writer.println(ChatMessage.error(
                        "Username '%s' is already taken. Try another.".formatted(name)).serialize());
            }
        }

        writer.println(ChatMessage.error(
                "Too many failed attempts. Disconnecting.").serialize());
        LOG.warn("Client from %s failed username negotiation after %d attempts",
                socket.getRemoteSocketAddress(), maxAttempts);
        return false;
    }

    /**
     * Main read loop: processes incoming messages and dispatches commands.
     */
    private void readLoop() throws IOException {
        String line;
        while (connected && (line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty()) continue;

            // Check for heartbeat pong responses
            try {
                ChatMessage incoming = ChatMessage.deserialize(line);
                if (incoming.type() == MessageType.HEARTBEAT_PONG) {
                    recordHeartbeatPong();
                    continue;
                }
            } catch (IllegalArgumentException e) {
                // Not a serialized ChatMessage — treat as raw text input
            }

            // Slash command or broadcast
            if (commandDispatcher.isCommand(line)) {
                commandDispatcher.dispatch(line, this);
            } else {
                // Broadcast to all including sender (chat echo)
                ChatMessage chatMsg = ChatMessage.chat(username, line);
                sessionManager.broadcast(chatMsg);
            }
        }
    }

    /**
     * Cleanup: unregister, announce leave, close resources.
     */
    private void cleanup() {
        connected = false;
        if (username != null) {
            sessionManager.unregister(username);
            sessionManager.broadcast(ChatMessage.leave(username));
            LOG.info("User '%s' disconnected — cleanup complete", username);
        }
    }
}
