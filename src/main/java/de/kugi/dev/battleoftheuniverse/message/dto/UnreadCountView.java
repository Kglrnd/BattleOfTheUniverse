package de.kugi.dev.battleoftheuniverse.message.dto;

/** {@code supportCount}: how many of the unread messages are support requests (only ever non-zero for admins). */
public record UnreadCountView(long count, long supportCount) {
}
