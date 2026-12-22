package she.she_instagram_web;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Protection proxy for every profile, post, comment and media entry point. */
@Component
class ProfileAccess {
    private final JdbcTemplate db;

    ProfileAccess(JdbcTemplate db) {
        this.db = db;
    }

    boolean blocks(String viewer, String target) {
        return exists("SELECT EXISTS(SELECT 1 FROM web_blocks WHERE blocker=? AND blocked=?)", viewer, target);
    }

    boolean separated(String viewer, String target) {
        return exists("""
            SELECT EXISTS(SELECT 1 FROM web_blocks WHERE
            (blocker=? AND blocked=?) OR (blocker=? AND blocked=?))
            """, viewer, target, target, viewer);
    }

    boolean canView(String viewer, String target) {
        return exists("""
            SELECT EXISTS(SELECT 1 FROM web_users u WHERE u.username=? AND (u.username=? OR (
                (u.is_private=FALSE OR EXISTS(SELECT 1 FROM web_follows f WHERE f.follower=? AND f.followed=u.username AND f.accepted))
                AND NOT EXISTS(SELECT 1 FROM web_blocks b WHERE
                    (b.blocker=? AND b.blocked=u.username) OR (b.blocker=u.username AND b.blocked=?))
            )))
            """, target, viewer, viewer, viewer, viewer);
    }

    boolean exists(String query, Object... args) {
        return Boolean.TRUE.equals(db.queryForObject(query, Boolean.class, args));
    }

    void lockPair(String first, String second) {
        int expected = first.equals(second) ? 1 : 2;
        if (db.queryForList("SELECT username FROM web_users WHERE username IN (?,?) ORDER BY username FOR UPDATE",
                String.class, first, second).size() != expected) throw Checks.missing();
    }
}
