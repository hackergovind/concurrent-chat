package com.chat.server;

import com.chat.server.command.CommandDispatcher;
import com.chat.server.logging.ChatLogger;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * High-throughput concurrent chat server.
 *
 * <p>Architecture summary:
 * <ul>
 *   <li><b>Thread Pool</b>: {@link ThreadPoolExecutor} with bounded max threads
 *       for resource pooling — prevents thread explosion under load</li>
 *   <li><b>Session Registry</b>: {@link SessionManager} backed by
 *       {@code ConcurrentHashMap} for lock-free reads</li>
 *   <li><b>Command System</b>: {@link CommandDispatcher} using the
 *       Command Pattern for extensible slash commands</li>
 *   <li><b>Heartbeat</b>: {@link HeartbeatMonitor} using
 *       {@code ScheduledExecutorService} for ghost connection pruning</li>
 *   <li><b>Shutdown Hook</b>: Graceful shutdown notifying all clients
 *       before the JVM terminates</li>
 * </ul>
 *
 * <p>Supports configuration via command-line arguments or environment
 * variables. Defaults to port 9000.
 */
public final class ChatServer {

    private static final ChatLogger LOG = ChatLogger.of(ChatServer.class);

    // ── Configuration ─────────────────────────────────────────────────────
    private static final int DEFAULT_PORT = 9000;
    private static final int CORE_POOL_SIZE = 4;
    private static final int MAX_POOL_SIZE = 100;
    private static final long KEEP_ALIVE_SECONDS = 60;

    // ── Components ────────────────────────────────────────────────────────
    private final int port;
    private final SessionManager sessionManager;
    private final CommandDispatcher commandDispatcher;
    private final HeartbeatMonitor heartbeatMonitor;
    private final ExecutorService threadPool;

    private volatile boolean running = true;
    private ServerSocket serverSocket;

    public ChatServer(int port) {
        this.port = port;
        this.sessionManager = new SessionManager();
        this.commandDispatcher = new CommandDispatcher(sessionManager);
        this.heartbeatMonitor = new HeartbeatMonitor(sessionManager);

        // Bounded thread pool with work queue for backpressure
        this.threadPool = new ThreadPoolExecutor(
                CORE_POOL_SIZE,
                MAX_POOL_SIZE,
                KEEP_ALIVE_SECONDS, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(50),    // Bounded queue
                r -> {
                    Thread t = new Thread(r);
                    t.setName("client-handler-" + t.threadId());
                    return t;
                },
                new ThreadPoolExecutor.CallerRunsPolicy() // Backpressure: caller thread handles overflow
        );
    }

    /**
     * Starts the server: binds the port, installs the shutdown hook,
     * starts the heartbeat monitor, and enters the accept loop.
     */
    public void start() {
        installShutdownHook();
        heartbeatMonitor.start();

        try {
            serverSocket = new ServerSocket(port);
            LOG.info("═══════════════════════════════════════════════");
            LOG.info("  Chat Server started on port %d", port);
            LOG.info("  Thread pool: core=%d, max=%d", CORE_POOL_SIZE, MAX_POOL_SIZE);
            LOG.info("  Heartbeat: active");
            LOG.info("  Waiting for connections...");
            LOG.info("═══════════════════════════════════════════════");

            acceptLoop();

        } catch (IOException e) {
            LOG.error("Failed to start server on port %d: %s", e, port, e.getMessage());
        } finally {
            shutdown();
        }
    }

    // ── Internal ──────────────────────────────────────────────────────────

    /**
     * Accepts incoming connections and submits them to the thread pool.
     */
    private void acceptLoop() throws IOException {
        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                LOG.info("New connection from %s", clientSocket.getRemoteSocketAddress());

                ClientHandler handler = new ClientHandler(
                        clientSocket, sessionManager, commandDispatcher);
                threadPool.submit(handler);

            } catch (IOException e) {
                if (running) {
                    LOG.error("Error accepting connection: %s", e.getMessage());
                }
                // If !running, the serverSocket was closed by shutdown — expected
            }
        }
    }

    /**
     * Graceful shutdown sequence:
     * 1. Stop accepting new connections
     * 2. Notify all connected clients
     * 3. Stop heartbeat monitor
     * 4. Shut down thread pool with timeout
     */
    private void shutdown() {
        if (!running) return;
        running = false;

        LOG.warn("Initiating graceful shutdown...");

        // 1. Notify all clients
        sessionManager.shutdownAll("Server process terminating");

        // 2. Stop heartbeat
        heartbeatMonitor.stop();

        // 3. Close server socket
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            LOG.error("Error closing server socket: %s", e.getMessage());
        }

        // 4. Shut down thread pool
        threadPool.shutdown();
        try {
            if (!threadPool.awaitTermination(10, TimeUnit.SECONDS)) {
                LOG.warn("Thread pool did not terminate in time — forcing shutdown");
                threadPool.shutdownNow();
            }
        } catch (InterruptedException e) {
            threadPool.shutdownNow();
            Thread.currentThread().interrupt();
        }

        LOG.info("Server shutdown complete.");
    }

    /**
     * Installs a JVM shutdown hook for Ctrl+C / SIGTERM handling.
     * Ensures all clients are notified before the process exits.
     */
    private void installShutdownHook() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LOG.warn("Shutdown hook triggered (Ctrl+C / SIGTERM)");
            shutdown();
        }, "shutdown-hook"));
        LOG.info("Shutdown hook installed.");
    }

    // ── Entry Point ───────────────────────────────────────────────────────

    public static void main(String[] args) {
        int port = DEFAULT_PORT;

        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
                if (port < 1 || port > 65535) {
                    System.err.println("Port must be between 1 and 65535. Using default: " + DEFAULT_PORT);
                    port = DEFAULT_PORT;
                }
            } catch (NumberFormatException e) {
                System.err.println("Invalid port number. Using default: " + DEFAULT_PORT);
            }
        }

        System.out.println("""
                ╔═══════════════════════════════════════════════════════╗
                ║           CONCURRENT CHAT SERVER v1.0                ║
                ║     Industrial-Grade • High-Throughput • Low-Latency ║
                ╚═══════════════════════════════════════════════════════╝
                """);

        new ChatServer(port).start();
    }
}
