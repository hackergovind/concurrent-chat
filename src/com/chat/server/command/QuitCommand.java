package com.chat.server.command;

import com.chat.protocol.ChatMessage;
import com.chat.server.ClientHandler;
import com.chat.server.SessionManager;

/**
 * Handles the {@code /quit} command — graceful client disconnection.
 */
public final class QuitCommand implements Command {

    @Override
    public void execute(ClientHandler sender, String[] args, SessionManager sessionManager) {
        sender.sendMessage(ChatMessage.system("Goodbye, " + sender.getUsername() + "!"));
        sender.disconnect();
    }

    @Override
    public String description() {
        return "Disconnect from the chat server";
    }
}
