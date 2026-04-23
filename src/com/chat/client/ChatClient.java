package com.chat.client;

import com.chat.protocol.ChatMessage;
import com.chat.protocol.MessageType;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketException;

/**
 * CLI-based chat client with non-blocking message listener.
 *
 * <p>Architecture:
 * <ul>
 *   <li><b>Main thread</b>: reads user input from {@code System.in}
 *       and sends it to the server</li>
 *   <li><b>Listener thread</b>: reads messages from the server socket
 *       and displays them on the console</li>
 * </ul>
 *
 * <p>Handles heartbeat transparently — auto-responds with
 * {@code HEARTBEAT_PONG} without displaying to the user.
 *
 * <p>Installs a shutdown hook for graceful disconnect on Ctrl+C.
 */
public final class ChatClient {

    private static final int DEFAULT_PORT = 9000;
    private static final String DEFAULT_HOST = "localhost";

    private final String host;
    private final int port;

    private volatile boolean running = true;
    private Socket socket;
    private PrintWriter writer;
    private BufferedReader serverReader;

    public ChatClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Connects to the server and starts the input/listener loops.
     */
    public void start() {
        try {
            socket = new Socket(host, port);
            writer = new PrintWriter(socket.getOutputStream(), true);
            serverReader = new BufferedReader(new InputStreamReader(socket.getInputStream()));

            installShutdownHook();

            System.out.println("""
                    ╔═══════════════════════════════════════════════════════╗
                    ║             CONCURRENT CHAT CLIENT v1.0              ║
                    ║          Connected to %s:%d                  ║
                    ╚═══════════════════════════════════════════════════════╝
                    """.formatted(host, port));

            // Start listener thread for incoming messages
            Thread listenerThread = new Thread(this::listenForMessages, "server-listener");
            listenerThread.setDaemon(true);
            listenerThread.start();

            // Main thread: read user input
            readUserInput();

        } catch (IOException e) {
            System.err.println("Failed to connect to %s:%d — %s".formatted(host, port, e.getMessage()));
        } finally {
            disconnect();
        }
    }

    // ── Internal ──────────────────────────────────────────────────────────

    /**
     * Listener thread: reads messages from the server and displays them.
     * Handles heartbeat pings transparently.
     */
    private void listenForMessages() {
        try {
            String line;
            while (running && (line = serverReader.readLine()) != null) {
                try {
                    ChatMessage message = ChatMessage.deserialize(line);

                    // Handle heartbeat pings transparently
                    if (message.type() == MessageType.HEARTBEAT_PING) {
                        writer.println(ChatMessage.heartbeatPong("client").serialize());
                        continue;
                    }

                    // Skip empty display strings (pongs, etc.)
                    String display = message.toDisplayString();
                    if (!display.isEmpty()) {
                        // Clear current input line, print message, restore prompt
                        System.out.print("\r\033[K"); // Clear line
                        System.out.println(display);
                        System.out.print("> ");
                        System.out.flush();
                    }

                } catch (IllegalArgumentException e) {
                    // Raw text from server (not a serialized ChatMessage)
                    System.out.println(line);
                }
            }
        } catch (SocketException e) {
            if (running) {
                System.err.println("\n[ERROR] Connection lost: " + e.getMessage());
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("\n[ERROR] I/O error: " + e.getMessage());
            }
        } finally {
            running = false;
        }
    }

    /**
     * Main thread: reads user input and sends to the server.
     */
    private void readUserInput() {
        try (BufferedReader consoleReader = new BufferedReader(new InputStreamReader(System.in))) {
            String input;
            while (running) {
                System.out.print("> ");
                System.out.flush();
                input = consoleReader.readLine();

                if (input == null) {
                    // Ctrl+D / EOF
                    break;
                }

                input = input.trim();
                if (input.isEmpty()) continue;

                writer.println(input);

                // Local handling: if user types /quit, stop the loop
                if (input.equalsIgnoreCase("/quit")) {
                    running = false;
                }
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("[ERROR] Input error: " + e.getMessage());
            }
        }
    }

    /**
     * Closes the connection and cleans up resources.
     */
    private void disconnect() {
        running = false;
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException e) {
            // Swallowed — tearing down
        }
        System.out.println("\nDisconnected. Goodbye!");
    }

    /**
     * Installs a shutdown hook for Ctrl+C handling.
     */
    private void installShutdownHook() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (running) {
                writer.println("/quit");
                disconnect();
            }
        }, "client-shutdown-hook"));
    }

    // ── Entry Point ───────────────────────────────────────────────────────

    public static void main(String[] args) {
        String host = DEFAULT_HOST;
        int port = DEFAULT_PORT;

        if (args.length >= 1) host = args[0];
        if (args.length >= 2) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                System.err.println("Invalid port. Using default: " + DEFAULT_PORT);
            }
        }

        new ChatClient(host, port).start();
    }
}
