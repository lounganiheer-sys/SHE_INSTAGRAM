package service;

import java.util.Arrays;
import java.util.List;

public class BannedWordsHandler implements ModerationHandler {
    private ModerationHandler next;
    private static final List<String> BANNED_WORDS = Arrays.asList("abuse", "hate", "kill", "scam", "badword");

    @Override
    public void setNext(ModerationHandler next) {
        this.next = next;
    }

    @Override
    public boolean handle(String content, String type) {
        String lower = content.toLowerCase();
        for (String word : BANNED_WORDS) {
            if (lower.contains(word)) {
                System.out.println("[Moderation - BannedWords] Removed " + type + ": contains '" + word + "'");
                return true; // Content removed
            }
        }
        return next != null && next.handle(content, type);
    }
}