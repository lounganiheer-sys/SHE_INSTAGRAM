package service;

import java.util.Objects;

/** Terminal handler: save reports that the automatic handlers did not remove. */
public class AdminReviewHandler implements ModerationHandler {
    private final Runnable enqueueForOwner;
    private ModerationHandler next;

    public AdminReviewHandler(Runnable enqueueForOwner) {
        this.enqueueForOwner = Objects.requireNonNull(enqueueForOwner);
    }

    @Override
    public void setNext(ModerationHandler next) {
        this.next = next;
    }

    @Override
    public boolean handle(String content, String type) {
        if (next != null && next.handle(content, type)) return true;
        enqueueForOwner.run();
        return false; // Keep reported content pending the post owner's decision.
    }
}
