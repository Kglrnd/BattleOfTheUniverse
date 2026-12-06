package de.kugi.dev.battleoftheuniverse.user.dto;

/** Length rule for every password a user chooses (registration, password change, invite). Mirrored in the frontend. */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_LENGTH = 100;

    private PasswordPolicy() {
    }
}
