package com.chat.server.command;

import com.chat.protocol.ChatMessage;
import com.chat.server.ClientHandler;
import com.chat.server.SessionManager;

import java.util.Map;

/**
 * Handles the {@code /help} command — displays all available commands.
 *
 * <p>Uses a Java 17+ Text Block for clean formatting of the help menu.
 * Dynamically builds the menu from the registered commands in the dispatcher.
 */
public final class HelpCommand implements Command {

    private final Map<String, Command> registry;

    /**
     * @param registry the command registry from the dispatcher (for dynamic help)
     */
    public HelpCommand(Map<String, Command> registry) {
        this.registry = registry;
    }

    @Override
    public void execute(ClientHandler sender, String[] args, SessionManager sessionManager) {
        StringBuilder help = new StringBuilder();
        help.append("""
                ╔═══════════════════════════════════════════╗
                ║           CHAT COMMANDS REFERENCE         ║
                ╠═══════════════════════════════════════════╣
                """);

        for (Map.Entry<String, Command> entry : registry.entrySet()) {
            help.append("║  /%-10s — %-26s ║%n".formatted(entry.getKey(), entry.getValue().description()));
        }

        help.append("""
                ╠═══════════════════════════════════════════╣
                ║  Type any text without '/' to broadcast   ║
                ╚═══════════════════════════════════════════╝""");

        sender.sendMessage(ChatMessage.system(help.toString()));
    }

    @Override
    public String description() {
        return "Show this help menu";
    }
}
