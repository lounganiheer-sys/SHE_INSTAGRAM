package she.she_instagram_web;

import java.time.Instant;
import java.util.List;
import model.FollowNotification;
import model.LikeNotification;
import model.Notification;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class Activity {
    record NewPost(String actor, String caption) {}
    record Like(String recipient, String actor) {}
    record Follow(String recipient, String actor, boolean requested) {}
    record Note(String recipient, String actor, String message) {}
    record Notice(String actor, String message, Instant createdAt) {}
    private final JdbcTemplate db;

    Activity(JdbcTemplate db) {
        this.db = db;
    }

    @EventListener
    void newPost(NewPost event) {
        String actor = event.actor();
        String caption = event.caption();
        db.update("""
            INSERT INTO web_notifications(recipient,actor,message)
            SELECT follower, ?, ? FROM web_follows WHERE followed=? AND accepted=TRUE
            """, actor, "@" + actor + " shared a new post" + (caption.isBlank() ? "." : ": " + caption), actor);
    }

    @EventListener
    void like(Like event) {
        publish(new LikeNotification(event.recipient(), event.actor()), event.actor());
    }

    @EventListener
    void follow(Follow event) {
        publish(new FollowNotification(event.recipient(), event.actor(), event.requested()), event.actor());
    }

    @EventListener
    void note(Note event) {
        publish(event.recipient(), event.actor(), event.message());
    }

    private void publish(Notification event, String actor) {
        publish(event.getRecipient(), actor, event.getMessage());
    }

    private void publish(String recipient, String actor, String message) {
        if (!recipient.equals(actor)) {
            db.update("INSERT INTO web_notifications(recipient,actor,message) VALUES (?,?,?)", recipient, actor, message);
        }
    }

    List<Notice> list(String viewer, int offset) {
        return db.query("""
            SELECT actor,message,created_at FROM web_notifications n WHERE recipient=?
            AND NOT EXISTS(SELECT 1 FROM web_blocks b WHERE
               (b.blocker=n.recipient AND b.blocked=n.actor) OR (b.blocker=n.actor AND b.blocked=n.recipient))
            ORDER BY id DESC LIMIT 30 OFFSET ?
            """, (rs, row) -> new Notice(rs.getString(1), rs.getString(2), rs.getTimestamp(3).toInstant()), viewer, offset);
    }
}
