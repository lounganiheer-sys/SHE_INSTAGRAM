package model;

public class FollowNotification extends Notification {
    private boolean isRequest;

    public FollowNotification(String recipient, String sender, boolean isRequest) {
        super(recipient, sender);
        this.isRequest = isRequest;
    }

    @Override
    public String getMessage() {
        return isRequest
                ? "@" + sender + " requested to follow you."
                : "@" + sender + " started following you.";
    }
}