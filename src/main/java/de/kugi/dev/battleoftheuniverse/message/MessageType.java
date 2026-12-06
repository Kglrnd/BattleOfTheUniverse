package de.kugi.dev.battleoftheuniverse.message;

public enum MessageType {
    PLAYER, SYSTEM,
    /** A player's request from the in-game support bubble, sent to every active admin. */
    SUPPORT
}
