package model;

public class LikeNotification extends Notification {
    public LikeNotification(String recipient, String sender) {
        super(recipient, sender);
    }

    @Override
    public String getMessage() {
        return "@" + sender + " liked your post.";
    }
}