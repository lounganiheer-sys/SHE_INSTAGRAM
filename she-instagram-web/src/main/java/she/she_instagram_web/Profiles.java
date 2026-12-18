package she.she_instagram_web;

import java.util.List;
import java.util.Locale;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Profiles {
    record Person(String username, String fullName, boolean isPrivate, boolean hasAvatar) {}
    record Profile(Person person, String bio, int followers, int following, int posts, String relationship, boolean canView) {}
    private final JdbcTemplate db;
    private final ProfileAccess access;
    private final ApplicationEventPublisher events;

    Profiles(JdbcTemplate db, ProfileAccess access, ApplicationEventPublisher events) {
        this.db = db;
        this.access = access;
        this.events = events;
    }

    static String handle(String username) {
        if (username == null || !username.matches("[a-zA-Z0-9_]{3,30}")) throw Checks.missing();
        return username.toLowerCase(Locale.ROOT);
    }

    Profile get(String viewer, String target) {
        if (access.separated(viewer, target)) throw Checks.missing();
        boolean canView = access.canView(viewer, target);
        return db.query("""
            SELECT username,full_name,is_private,avatar IS NOT NULL,bio,
             (SELECT COUNT(*) FROM web_follows WHERE followed=u.username AND accepted) AS followers,
             (SELECT COUNT(*) FROM web_follows WHERE follower=u.username AND accepted) AS following,
             (SELECT COUNT(*) FROM web_posts WHERE username=u.username) AS posts,
             (SELECT accepted FROM web_follows WHERE follower=? AND followed=u.username) AS relationship
            FROM web_users u WHERE username=?
            """, (rs, row) -> {
                boolean following = rs.getBoolean("relationship");
                Boolean accepted = rs.wasNull() ? null : following;
                Person person = new Person(rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getBoolean(4));
                String relationship = viewer.equals(target) ? "self" : accepted == null ? "none" : accepted ? "following" : "pending";
                return new Profile(person, rs.getString("bio"), rs.getInt("followers"), rs.getInt("following"),
                        canView ? rs.getInt("posts") : 0, relationship, canView);
            }, viewer, target).stream().findFirst().orElseThrow(Checks::missing);
    }

    List<Person> search(String viewer, String raw, int offset) {
        String query = Checks.text(raw, 0, 120, "Search").toLowerCase(Locale.ROOT);
        return db.query("""
            SELECT u.username,u.full_name,u.is_private,u.avatar IS NOT NULL FROM web_users u
            WHERE u.username<>? AND (LOCATE(?,u.username)>0 OR LOCATE(?,LOWER(u.full_name))>0)
            AND NOT EXISTS(SELECT 1 FROM web_blocks b WHERE
              (b.blocker=? AND b.blocked=u.username) OR (b.blocker=u.username AND b.blocked=?))
            ORDER BY u.username LIMIT 30 OFFSET ?
            """, (rs, rn) -> new Person(rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getBoolean(4)),
                viewer, query, query, viewer, viewer, offset);
    }

    List<Person> requests(String viewer, int offset) {
        return db.query("""
            SELECT u.username,u.full_name,u.is_private,u.avatar IS NOT NULL FROM web_follows f
            JOIN web_users u ON u.username=f.follower WHERE f.followed=? AND NOT f.accepted ORDER BY u.username LIMIT 30 OFFSET ?
            """, (rs, rn) -> new Person(rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getBoolean(4)), viewer, offset);
    }

    List<String> blocked(String viewer) {
        return db.queryForList("SELECT blocked FROM web_blocks WHERE blocker=? ORDER BY blocked", String.class, viewer);
    }

    byte[] avatar(String viewer, String target) {
        if (access.separated(viewer, target)) throw Checks.missing();
        byte[] bytes = db.query("SELECT avatar FROM web_users WHERE username=?",
                (rs, row) -> rs.getBytes(1), target).stream().filter(java.util.Objects::nonNull)
                .findFirst().orElseThrow(Checks::missing);
        return bytes;
    }

    @Transactional
    void edit(String viewer, String name, String bio, boolean isPrivate, byte[] avatar, boolean removeAvatar) {
        access.lockPair(viewer, viewer);
        db.update("UPDATE web_users SET full_name=?,bio=?,is_private=? WHERE username=?",
                Checks.text(name, 1, 120, "Full name"), Checks.text(bio, 0, 500, "Bio"), isPrivate, viewer);
        if (avatar != null || removeAvatar) db.update("UPDATE web_users SET avatar=? WHERE username=?", avatar, viewer);
    }

    @Transactional
    void follow(String viewer, String target, boolean wanted) {
        checkOther(viewer, target);
        access.lockPair(viewer, target);
        if (access.separated(viewer, target)) throw Checks.missing();
        if (!wanted) {
            db.update("DELETE FROM web_follows WHERE follower=? AND followed=?", viewer, target);
            return;
        }
        if (access.exists("SELECT EXISTS(SELECT 1 FROM web_follows WHERE follower=? AND followed=?)", viewer, target)) return;
        boolean privateProfile = Boolean.TRUE.equals(db.queryForObject("SELECT is_private FROM web_users WHERE username=?",
                Boolean.class, target));
        db.update("INSERT INTO web_follows(follower,followed,accepted) VALUES (?,?,?)", viewer, target, !privateProfile);
        events.publishEvent(new Activity.Follow(target, viewer, privateProfile));
    }

    @Transactional
    void resolve(String viewer, String requester, boolean approve) {
        checkOther(viewer, requester);
        access.lockPair(viewer, requester);
        if (!approve) {
            db.update("DELETE FROM web_follows WHERE follower=? AND followed=? AND NOT accepted", requester, viewer);
        } else if (!access.separated(viewer, requester) && db.update("""
            UPDATE web_follows SET accepted=TRUE WHERE follower=? AND followed=? AND NOT accepted
            """, requester, viewer) > 0) {
            events.publishEvent(new Activity.Note(requester, viewer, "@" + viewer + " approved your follow request."));
        }
    }

    @Transactional
    void block(String viewer, String target, boolean wanted) {
        checkOther(viewer, target);
        access.lockPair(viewer, target);
        if (wanted) {
            if (!access.blocks(viewer, target)) {
                db.update("INSERT INTO web_blocks(blocker,blocked) VALUES (?,?)", viewer, target);
            }
            db.update("DELETE FROM web_follows WHERE (follower=? AND followed=?) OR (follower=? AND followed=?)",
                    viewer, target, target, viewer);
        } else {
            db.update("DELETE FROM web_blocks WHERE blocker=? AND blocked=?", viewer, target);
        }
    }

    private static void checkOther(String viewer, String target) {
        if (viewer.equals(target)) throw Checks.bad("Choose another account.");
    }
}
