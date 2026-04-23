package com.chat.server.command;

import com.chat.protocol.ChatMessage;
import com.chat.server.ClientHandler;
import com.chat.server.SessionManager;

import java.util.List;

/**
 * Handles the {@code /list} command — displays all online users.
 */
public final class ListCommand implements Command {

    @Override
    public void execute(ClientHandler sender, String[] args, SessionManager sessionManager) {
        List<String> users = sessionManager.getActiveUsers();

        String userList = users.isEmpty()
                ? "No other users online."
                : "Online users (%d):\n".formatted(users.size()) +
                  users.stream()
                       .map(u -> u.equals(sender.getUsername()) ? "  • %s (you)".formatted(u) : "  • %s".formatted(u))
                       .reduce("", (a, b) -> a + "\n" + b).trim();

        sender.sendMessage(ChatMessage.system(userList));
    }

    @Override
    public String description() {
        return "List all online users";
    }
}
