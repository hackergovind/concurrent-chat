package com.chat.server.command;

import com.chat.protocol.ChatMessage;
import com.chat.server.ClientHandler;
import com.chat.server.SessionManager;
import com.chat.server.logging.ChatLogger;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central registry and dispatcher for slash commands.
 *
 * <p>Implements the <b>Command Pattern</b>: decouples the parsing
 * of user input from the execution logic. New commands are added
 * via {@link #register(String, Command)} without modifying this class
 * (Open/Closed Principle).
 *
 * <p>Maintains insertion order via {@link LinkedHashMap} so /help
 * displays commands in registration order.
 */
public final class CommandDispatcher {

    private static final ChatLogger LOG = ChatLogger.of(CommandDispatcher.class);
    private static final String COMMAND_PREFIX = "/";

    private final Map<String, Command> commands = new LinkedHashMap<>();
    private final SessionManager sessionManager;

    public CommandDispatcher(SessionManager sessionManager) {
        this.sessionManager = sessionManager;
        registerDefaults();
    }

    /**
     * Registers a command under the given name.
     *
     * @param name    the command name (without the '/' prefix)
     * @param command the command implementation
     */
    public void register(String name, Command command) {
        commands.put(name.toLowerCase(), command);
        LOG.info("Registered command: /%s", name);
    }

    /**
     * Returns an unmodifiable view of the command registry.
     * Used by {@link HelpCommand} for dynamic help generation.
     */
    public Map<String, Command> getRegistry() {
        return Collections.unmodifiableMap(commands);
    }

    /**
     * Determines if the given input is a slash command.
     */
    public boolean isCommand(String input) {
        return input != null && input.startsWith(COMMAND_PREFIX);
    }

    /**
     * Parses and dispatches a slash command.
     *
     * @param input  the raw input string (e.g., "/msg alice hello")
     * @param sender the client handler that issued the command
     */
    public void dispatch(String input, ClientHandler sender) {
        String[] parts = input.trim().split("\\s+");
        String commandName = parts[0].substring(1).toLowerCase(); // strip '/'

        Command command = commands.get(commandName);
        if (command == null) {
            sender.sendMessage(ChatMessage.error(
                    "Unknown command: /%s. Type /help for available commands.".formatted(commandName)));
            LOG.warn("Unknown command '/%s' from user '%s'", commandName, sender.getUsername());
            return;
        }

        LOG.info("Dispatching /%s from user '%s'", commandName, sender.getUsername());
        command.execute(sender, parts, sessionManager);
    }

    // ── Internal ──────────────────────────────────────────────────────────

    private void registerDefaults() {
        register("list", new ListCommand());
        register("msg", new MsgCommand());
        register("quit", new QuitCommand());
        // HelpCommand needs the registry reference — register last
        register("help", new HelpCommand(commands));
    }
}
