package model;

public abstract class Notification {
    protected String recipient;
    protected String sender;

    public Notification(String recipient, String sender) {
        this.recipient = recipient;
        this.sender = sender;
    }

    public String getRecipient() { return recipient; }
    public abstract String getMessage();
}