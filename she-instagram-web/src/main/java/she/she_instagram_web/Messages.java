package she.she_instagram_web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Messages {
    record Thread(String id, String other, Instant updatedAt) {}
    record Conversation(String other, List<Message> messages) {}
    record Message(String id, String sender, String body, Instant sentAt) {}
    private final JdbcTemplate db;
    private final ProfileAccess access;

    Messages(JdbcTemplate db, ProfileAccess access) {
        this.db = db;
        this.access = access;
    }

    List<Thread> inbox(String viewer, int offset) {
        return db.query("""
            SELECT c.id,CASE WHEN c.first_user=? THEN c.second_user ELSE c.first_user END AS other,c.updated_at
            FROM web_conversations c
            WHERE (c.first_user=? OR c.second_user=?) AND NOT EXISTS(
                SELECT 1 FROM web_blocks b WHERE (b.blocker=c.first_user AND b.blocked=c.second_user)
                OR (b.blocker=c.second_user AND b.blocked=c.first_user))
            ORDER BY updated_at DESC,id DESC LIMIT 30 OFFSET ?
            """, (rs, row) -> new Thread(rs.getString(1), rs.getString(2), rs.getTimestamp(3).toInstant()),
                viewer, viewer, viewer, offset);
    }

    Conversation read(String viewer, String id, int offset) {
        String other = other(viewer, id);
        if (access.separated(viewer, other)) throw Checks.missing();
        return new Conversation(other, db.query("""
            SELECT id,sender,body,sent_at FROM web_messages WHERE conversation_id=?
            ORDER BY sent_at DESC,id DESC LIMIT 30 OFFSET ?
            """, (rs, row) -> new Message(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getTimestamp(4).toInstant()), id, offset));
    }

    @Transactional
    public String send(String viewer, String target, String text) {
        if (viewer.equals(target)) throw Checks.bad("Choose another account.");
        String body = Checks.text(text, 1, 2000, "Message");
        access.lockPair(viewer, target);
        if (!access.canView(viewer, target)) throw Checks.forbidden();
        String first = viewer.compareTo(target) < 0 ? viewer : target;
        String second = first.equals(viewer) ? target : viewer;
        db.update("""
            INSERT INTO web_conversations(id,first_user,second_user) VALUES (?,?,?)
            ON DUPLICATE KEY UPDATE updated_at=CURRENT_TIMESTAMP(3)
            """, UUID.randomUUID().toString(), first, second);
        String id = db.queryForObject("SELECT id FROM web_conversations WHERE first_user=? AND second_user=?",
                String.class, first, second);
        db.update("INSERT INTO web_messages(id,conversation_id,sender,body) VALUES (?,?,?,?)",
                UUID.randomUUID().toString(), id, viewer, body);
        return id;
    }

    private String other(String viewer, String id) {
        return db.query("""
            SELECT CASE WHEN first_user=? THEN second_user ELSE first_user END FROM web_conversations
            WHERE id=? AND (first_user=? OR second_user=?)
            """, (rs, row) -> rs.getString(1), viewer, id, viewer, viewer).stream().findFirst().orElseThrow(Checks::missing);
    }
}
