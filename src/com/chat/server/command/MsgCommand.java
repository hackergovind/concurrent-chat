package com.chat.server.command;

import com.chat.protocol.ChatMessage;
import com.chat.server.ClientHandler;
import com.chat.server.SessionManager;

/**
 * Handles the {@code /msg <username> <message>} command — sends a private message.
 *
 * <p>Uses O(1) lookup via {@link SessionManager#getClient(String)} for
 * direct routing without broadcasting to all users.
 */
public final class MsgCommand implements Command {

    @Override
    public void execute(ClientHandler sender, String[] args, SessionManager sessionManager) {
        if (args.length < 3) {
            sender.sendMessage(ChatMessage.error("Usage: /msg <username> <message>"));
            return;
        }

        String targetUsername = args[1];
        // Reconstruct the message body from remaining args
        StringBuilder bodyBuilder = new StringBuilder();
        for (int i = 2; i < args.length; i++) {
            if (i > 2) bodyBuilder.append(' ');
            bodyBuilder.append(args[i]);
        }
        String body = bodyBuilder.toString();

        // Self-message check
        if (targetUsername.equalsIgnoreCase(sender.getUsername())) {
            sender.sendMessage(ChatMessage.error("You cannot send a private message to yourself."));
            return;
        }

        // O(1) direct lookup
        ClientHandler target = sessionManager.getClient(targetUsername);
        if (target == null) {
            sender.sendMessage(ChatMessage.error("User '%s' is not online.".formatted(targetUsername)));
            return;
        }

        // Deliver to target
        ChatMessage privateMsg = ChatMessage.privateMsg(sender.getUsername(), targetUsername, body);
        target.sendMessage(privateMsg);

        // Confirmation to sender
        sender.sendMessage(ChatMessage.system("[DM to %s]: %s".formatted(targetUsername, body)));
    }

    @Override
    public String description() {
        return "Send a private message: /msg <username> <message>";
    }
}
