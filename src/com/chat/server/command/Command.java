package com.chat.server.command;

import com.chat.server.ClientHandler;
import com.chat.server.SessionManager;

/**
 * Command Pattern interface for all slash commands.
 *
 * <p>Sealed to restrict implementations to known command types,
 * ensuring exhaustive pattern matching and compile-time safety.
 * New commands are added by:
 * <ol>
 *   <li>Creating a new class that implements this interface</li>
 *   <li>Adding it to the permits clause</li>
 *   <li>Registering it in {@link CommandDispatcher}</li>
 * </ol>
 *
 * @see CommandDispatcher
 */
public sealed interface Command
        permits ListCommand, MsgCommand, QuitCommand, HelpCommand {

    /**
     * Executes this command.
     *
     * @param sender         the client handler that issued the command
     * @param args           the parsed arguments (first element is the command name)
     * @param sessionManager the session registry for lookups and broadcasts
     */
    void execute(ClientHandler sender, String[] args, SessionManager sessionManager);

    /**
     * Returns a short description for the /help menu.
     *
     * @return the command description
     */
    String description();
}
