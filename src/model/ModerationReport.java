package model;

/** Immutable snapshot for the currently logged-in post owner's review screen. */
public record ModerationReport(long id, String postId, String reporter,
                               String type, String content, String postCaption) {
}
