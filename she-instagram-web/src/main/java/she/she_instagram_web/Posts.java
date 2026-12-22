package she.she_instagram_web;

import java.time.Instant;
import java.util.List;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import java.sql.Statement;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import model.ModerationReport;
import model.Post;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import service.AdminReviewHandler;
import service.BannedWordsHandler;
import service.SpamCheckHandler;

@Service
class Posts {
    record Card(String id, String username, String fullName, boolean hasAvatar, String caption, int photoCount,
                Instant createdAt, boolean liked, int likes, int comments, boolean video) {}
    record Comment(long id, String username, String body, Long parentId, int depth) {}
    record Content(String owner, String caption) {}
    private static final String CARDS = """
        SELECT p.id,p.username,u.full_name,u.avatar IS NOT NULL,p.caption,p.photo_count,p.created_at,
          EXISTS(SELECT 1 FROM web_likes l WHERE l.post_id=p.id AND l.username=?),
          (SELECT COUNT(*) FROM web_likes l WHERE l.post_id=p.id),
          (SELECT COUNT(*) FROM web_comments c WHERE c.post_id=p.id AND NOT EXISTS(SELECT 1 FROM web_blocks b WHERE
             (b.blocker=? AND b.blocked=c.username) OR (b.blocker=c.username AND b.blocked=?))),
          EXISTS(SELECT 1 FROM web_videos v WHERE v.post_id=p.id)
        FROM web_posts p JOIN web_users u ON u.username=p.username
        """;
    private static final String COMMENT_VISIBILITY = """
        AND NOT EXISTS(SELECT 1 FROM web_blocks b WHERE
             (b.blocker=? AND b.blocked=c.username) OR (b.blocker=c.username AND b.blocked=?))
        """;

    private final JdbcTemplate db;
    private final ProfileAccess access;
    private final ApplicationEventPublisher events;
    private static final Pattern MENTION = Pattern.compile("(?<![a-zA-Z0-9_.@])@([a-zA-Z0-9_]{3,30})(?![a-zA-Z0-9_])");
    private final RowMapper<Card> card = (rs, row) -> new Card(rs.getString(1), rs.getString(2), rs.getString(3),
            rs.getBoolean(4), rs.getString(5), rs.getInt(6), rs.getTimestamp(7).toInstant(),
            rs.getBoolean(8), rs.getInt(9), rs.getInt(10), rs.getBoolean(11));
    private final RowMapper<Comment> comment = (rs, row) -> new Comment(rs.getLong(1), rs.getString(2), rs.getString(3),
            rs.getObject(4, Long.class), rs.getInt(5));

    Posts(JdbcTemplate db, ProfileAccess access, ApplicationEventPublisher events) {
        this.db = db;
        this.access = access;
        this.events = events;
    }

    List<Card> feed(String viewer, int offset) {
        return db.query(CARDS + """
            WHERE (p.username=? OR EXISTS(
               SELECT 1 FROM web_follows f WHERE f.follower=? AND f.followed=p.username AND f.accepted))
            AND NOT EXISTS(SELECT 1 FROM web_blocks b WHERE
              (b.blocker=? AND b.blocked=p.username) OR (b.blocker=p.username AND b.blocked=?))
            ORDER BY p.created_at DESC,p.id DESC LIMIT 20 OFFSET ?
            """, card, viewer, viewer, viewer, viewer, viewer, viewer, viewer, offset);
    }

    List<Card> profile(String viewer, String owner, int offset) {
        if (!access.canView(viewer, owner)) throw Checks.missing();
        return db.query(CARDS + """
            WHERE p.username=? ORDER BY p.created_at DESC,p.id DESC LIMIT 20 OFFSET ?
            """, card, viewer, viewer, viewer, owner, offset);
    }

    @Transactional
    void create(Post post, List<byte[]> images, List<byte[]> previews) {
        access.lockPair(post.getUsername(), post.getUsername());
        db.update("INSERT INTO web_posts(id,username,caption,photo_count) VALUES (?,?,?,?)",
                post.getId(), post.getUsername(), post.getCaption(), images.size());
        for (int i = 0; i < images.size(); i++) {
            db.update("INSERT INTO web_photos(post_id,position,image) VALUES (?,?,?)", post.getId(), i, images.get(i));
            db.update("INSERT INTO web_photo_previews(post_id,position,preview) VALUES (?,?,?)", post.getId(), i, previews.get(i));
        }
        events.publishEvent(new Activity.NewPost(post.getUsername(), post.getCaption()));
        notifyMentions(post.getUsername(), post.getUsername(), "", post.getCaption(), "post");
    }

    @Transactional
    public String createVideo(String owner, String caption, byte[] data) {
        access.lockPair(owner, owner);
        String id = UUID.randomUUID().toString();
        db.update("INSERT INTO web_posts(id,username,caption,photo_count) VALUES (?,?,?,0)", id, owner, caption);
        db.update("INSERT INTO web_videos(post_id,byte_length) VALUES (?,?)", id, data.length);
        for (int start = 0; start < data.length; start += Videos.CHUNK) {
            db.update("INSERT INTO web_video_chunks(post_id,position,payload) VALUES (?,?,?)",
                    id, start / Videos.CHUNK, Arrays.copyOfRange(data, start, Math.min(start+Videos.CHUNK,data.length)));
        }
        events.publishEvent(new Activity.NewPost(owner, caption));
        notifyMentions(owner, owner, "", caption, "post");
        return id;
    }

    @Transactional
    public void edit(String viewer, String id, String raw) {
        Content content = lockVisible(viewer, id);
        if (!viewer.equals(content.owner())) throw Checks.forbidden();
        String caption = Checks.text(raw, 0, 1000, "Caption");
        db.update("UPDATE web_posts SET caption=? WHERE id=?", caption, id);
        notifyMentions(viewer, viewer, content.caption(), caption, "post");
    }

    byte[] preview(String viewer, String id, int position) {
        visible(viewer, id);
        return db.query("SELECT preview FROM web_photo_previews WHERE post_id=? AND position=?",
                (rs, row) -> rs.getBytes(1), id, position).stream().findFirst().orElseGet(() -> fullImage(id, position));
    }

    byte[] image(String viewer, String id, int position) {
        visible(viewer, id);
        return fullImage(id, position);
    }

    private byte[] fullImage(String id, int position) {
        return db.query("SELECT image FROM web_photos WHERE post_id=? AND position=?",
                (rs, row) -> rs.getBytes(1), id, position).stream().findFirst().orElseThrow(Checks::missing);
    }

    List<Comment> comments(String viewer, String id, long after) {
        visible(viewer, id);
        return db.query("""
            SELECT c.id,c.username,c.body,
                CASE WHEN NOT EXISTS(SELECT 1 FROM web_comments parent JOIN web_blocks b
                     ON ((b.blocker=? AND b.blocked=parent.username) OR (b.blocker=parent.username AND b.blocked=?))
                     WHERE parent.id=r.parent_id) THEN r.parent_id END,COALESCE(r.depth,0)
            FROM web_comments c LEFT JOIN web_comment_replies r ON r.reply_id=c.id WHERE c.post_id=? AND c.id>?
            """
                + COMMENT_VISIBILITY + " ORDER BY c.id LIMIT 30", comment, viewer, viewer, id, after, viewer, viewer);
    }

    @Transactional
    void like(String viewer, String id, boolean wanted) {
        Content content = lockVisible(viewer, id);
        if (wanted) {
            if (!access.exists("SELECT EXISTS(SELECT 1 FROM web_likes WHERE post_id=? AND username=?)", id, viewer)) {
                db.update("INSERT INTO web_likes(post_id,username) VALUES (?,?)", id, viewer);
                events.publishEvent(new Activity.Like(content.owner(), viewer));
            }
        } else {
            db.update("DELETE FROM web_likes WHERE post_id=? AND username=?", id, viewer);
        }
    }

    @Transactional
    void comment(String viewer, String id, String raw, Long parentId) {
        Content content = lockVisible(viewer, id);
        String body = Checks.text(raw, 1, 1000, "Comment");
        if (new BannedWordsHandler().handle(body, "Comment")) {
            throw Checks.bad("This comment was blocked by moderation.");
        }
        if (parentId == null) {
            db.update("INSERT INTO web_comments(post_id,username,body) VALUES (?,?,?)", id, viewer, body);
        } else {
            Comment parent = db.query("""
                SELECT c.id,c.username,c.body,r.parent_id,COALESCE(r.depth,0)
                FROM web_comments c LEFT JOIN web_comment_replies r ON r.reply_id=c.id
                WHERE c.post_id=? AND c.id=?
                """ + COMMENT_VISIBILITY, comment, id, parentId, viewer, viewer).stream().findFirst().orElseThrow(Checks::missing);
            if (parent.depth() >= 4) throw Checks.bad("Reply threads can be nested up to four levels.");
            var key = new GeneratedKeyHolder();
            db.update(connection -> {
                var insert = connection.prepareStatement(
                        "INSERT INTO web_comments(post_id,username,body) VALUES (?,?,?)", Statement.RETURN_GENERATED_KEYS);
                insert.setString(1, id);
                insert.setString(2, viewer);
                insert.setString(3, body);
                return insert;
            }, key);
            db.update("INSERT INTO web_comment_replies(reply_id,parent_id,depth) VALUES (?,?,?)",
                    java.util.Objects.requireNonNull(key.getKey()).longValue(), parentId, parent.depth()+1);
            if (!parent.username().equals(content.owner()) && access.canView(parent.username(), content.owner())) {
                events.publishEvent(new Activity.Note(parent.username(), viewer, "@" + viewer + " replied to your comment."));
            }
        }
        events.publishEvent(new Activity.Note(content.owner(), viewer, "@" + viewer + " commented on your post."));
        notifyMentions(viewer, content.owner(), "", body, "comment");
    }

    private void notifyMentions(String actor, String owner, String previous, String text, String type) {
        var targets = mentions(text);
        targets.removeAll(mentions(previous));
        for (String target : targets) {
            if (!target.equals(actor) && !access.separated(actor, target) && access.canView(target, owner)
                    && access.exists("SELECT EXISTS(SELECT 1 FROM web_users WHERE username=?)", target)) {
                events.publishEvent(new Activity.Note(target, actor, "@" + actor + " mentioned you in a " + type + "."));
            }
        }
    }

    private static LinkedHashSet<String> mentions(String text) {
        var targets = new LinkedHashSet<String>();
        var matcher = MENTION.matcher(text);
        while (targets.size() < 10 && matcher.find()) targets.add(matcher.group(1).toLowerCase(Locale.ROOT));
        return targets;
    }

    @Transactional
    void delete(String viewer, String id) {
        Content content = lockVisible(viewer, id);
        if (!viewer.equals(content.owner())) throw Checks.forbidden();
        db.update("DELETE FROM web_posts WHERE id=?", id);
    }

    @Transactional
    String report(String viewer, String id, Long commentId) {
        Content content = lockVisible(viewer, id);
        String type = commentId == null ? "Post" : "Comment";
        String body = content.caption();
        if (commentId != null) {
            body = db.query("SELECT c.id,c.username,c.body,NULL,0 FROM web_comments c WHERE c.post_id=? AND c.id=? "
                    + COMMENT_VISIBILITY, comment, id, commentId, viewer, viewer).stream()
                    .findFirst().orElseThrow(Checks::missing).body();
        }
        BannedWordsHandler banned = new BannedWordsHandler();
        SpamCheckHandler spam = new SpamCheckHandler();
        banned.setNext(spam);
        boolean[] queued = {false};
        spam.setNext(new AdminReviewHandler(() -> {
            String target = commentId == null ? "post" : "comment:" + commentId;
            if (!access.exists("SELECT EXISTS(SELECT 1 FROM web_reports WHERE post_id=? AND reporter=? AND target=?)",
                    id, viewer, target)) {
                db.update("INSERT INTO web_reports(post_id,reporter,comment_id,target) VALUES (?,?,?,?)",
                        id, viewer, commentId, target);
                queued[0] = true;
                events.publishEvent(new Activity.Note(content.owner(), viewer,
                        "A " + type.toLowerCase(java.util.Locale.ROOT) + " was reported on your profile."));
            }
        }));
        if (banned.handle(body, type)) {
            remove(id, commentId);
            return type + " removed by moderation.";
        }
        return queued[0] ? type + " sent for review." : "Your report is already awaiting review.";
    }

    List<ModerationReport> reports(String owner, int offset) {
        return db.query("""
            SELECT r.id,r.post_id,r.reporter,r.comment_id,c.body,p.caption FROM web_reports r
            JOIN web_posts p ON p.id=r.post_id LEFT JOIN web_comments c ON c.id=r.comment_id
            WHERE p.username=? ORDER BY r.id DESC LIMIT 30 OFFSET ?
            """, (rs, row) -> {
                boolean isPost = rs.getObject(4) == null;
                return new ModerationReport(rs.getLong(1), rs.getString(2), rs.getString(3),
                        isPost ? "Post" : "Comment", isPost ? rs.getString(6) : rs.getString(5), rs.getString(6));
            }, owner, offset);
    }

    @Transactional
    void resolve(String owner, long reportId, boolean removeContent) {
        String postId = db.query("SELECT post_id FROM web_reports WHERE id=?",
                (rs, row) -> rs.getString(1), reportId).stream().findFirst().orElseThrow(Checks::missing);
        Content content = lockVisible(owner, postId);
        if (!owner.equals(content.owner())) throw Checks.missing();
        var rows = db.query("SELECT comment_id FROM web_reports WHERE id=?", (rs, row) -> rs.getObject(1, Long.class), reportId);
        if (rows.isEmpty()) throw Checks.missing();
        if (removeContent) remove(postId, rows.getFirst());
        else db.update("DELETE FROM web_reports WHERE id=?", reportId);
    }

    private void remove(String id, Long commentId) {
        if (commentId == null) db.update("DELETE FROM web_posts WHERE id=?", id);
        else db.update("DELETE FROM web_comments WHERE post_id=? AND id=?", id, commentId);
    }

    Content visible(String viewer, String id) {
        Content post = content(id, false);
        if (!access.canView(viewer, post.owner())) throw Checks.missing();
        return post;
    }

    private Content lockVisible(String viewer, String id) {
        Content post = content(id, false);
        access.lockPair(viewer, post.owner());
        Content locked = content(id, true);
        if (!access.canView(viewer, locked.owner())) throw Checks.missing();
        return locked;
    }

    private Content content(String id, boolean lock) {
        return db.query("SELECT username,caption FROM web_posts WHERE id=?" + (lock ? " FOR UPDATE" : ""),
                (rs, row) -> new Content(rs.getString(1), rs.getString(2)), id).stream().findFirst()
                .orElseThrow(Checks::missing);
    }
}
