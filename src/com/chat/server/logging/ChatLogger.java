package com.chat.server.logging;

import java.io.PrintStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Lightweight, thread-safe structured logger for the chat server.
 *
 * <p>Output format:
 * {@code [2026-04-16T19:08:18] [INFO ] [ClassName] Message text}
 *
 * <p>Usage:
 * <pre>{@code
 * private static final ChatLogger LOG = ChatLogger.of(MyClass.class);
 * LOG.info("Server started on port %d", port);
 * }</pre>
 */
public final class ChatLogger {

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final PrintStream OUT = System.out;
    private static final PrintStream ERR = System.err;
    private static final Object LOCK = new Object();

    private final String tag;

    private ChatLogger(String tag) {
        this.tag = tag;
    }

    /**
     * Creates a logger tagged with the simple name of the given class.
     *
     * @param clazz the source class
     * @return a new ChatLogger instance
     */
    public static ChatLogger of(Class<?> clazz) {
        return new ChatLogger(clazz.getSimpleName());
    }

    /**
     * Logs an INFO-level message.
     *
     * @param message the message format string
     * @param args    optional format arguments
     */
    public void info(String message, Object... args) {
        log(Level.INFO, OUT, message, args);
    }

    /**
     * Logs a WARN-level message.
     *
     * @param message the message format string
     * @param args    optional format arguments
     */
    public void warn(String message, Object... args) {
        log(Level.WARN, ERR, message, args);
    }

    /**
     * Logs an ERROR-level message.
     *
     * @param message the message format string
     * @param args    optional format arguments
     */
    public void error(String message, Object... args) {
        log(Level.ERROR, ERR, message, args);
    }

    /**
     * Logs an ERROR-level message with an associated throwable.
     *
     * @param message   the message format string
     * @param throwable the exception to log
     * @param args      optional format arguments
     */
    public void error(String message, Throwable throwable, Object... args) {
        synchronized (LOCK) {
            String formatted = formatMessage(Level.ERROR, message, args);
            ERR.println(formatted);
            throwable.printStackTrace(ERR);
        }
    }

    // ── Internal ──────────────────────────────────────────────────────────

    private void log(Level level, PrintStream stream, String message, Object... args) {
        synchronized (LOCK) {
            String formatted = formatMessage(level, message, args);
            stream.println(formatted);
        }
    }

    private String formatMessage(Level level, String message, Object... args) {
        String timestamp = LocalDateTime.now().format(FORMATTER);
        String body = (args.length > 0) ? message.formatted(args) : message;
        return "[%s] [%-5s] [%s] %s".formatted(timestamp, level.name(), tag, body);
    }

    /**
     * Log levels with consistent 5-char padding.
     */
    private enum Level {
        INFO,
        WARN,
        ERROR
    }
}
