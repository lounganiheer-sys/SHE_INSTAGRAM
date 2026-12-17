package service;

public interface ModerationHandler {
    void setNext(ModerationHandler next);
    // Returns true if content is REMOVED/BLOCKED, false if it passes
    boolean handle(String content, String type);
}