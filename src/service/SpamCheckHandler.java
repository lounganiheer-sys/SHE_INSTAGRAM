package service;

public class SpamCheckHandler implements ModerationHandler {
    private ModerationHandler next;

    @Override
    public void setNext(ModerationHandler next) {
        this.next = next;
    }

    @Override
    public boolean handle(String content, String type) {
        if (content.contains("http://") || content.contains("free money") || content.length() > 300) {
            System.out.println("[Moderation - SpamCheck] Removed " + type + ": detected as spam.");
            return true; // Content removed
        }
        return next != null && next.handle(content, type);
    }
}