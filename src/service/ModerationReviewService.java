package service;

import model.ModerationReport;
import java.sql.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Own-post moderation only. There is no global admin account or role. */
public class ModerationReviewService {

    private static final String CREATE_TABLE = """
            CREATE TABLE IF NOT EXISTS moderation_reports (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                post_id VARCHAR(64) NOT NULL,
                reporter VARCHAR(64) NOT NULL,
                content_type VARCHAR(12) NOT NULL,
                content_text TEXT NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                INDEX (post_id),
                FOREIGN KEY (post_id) REFERENCES posts(id) ON DELETE CASCADE
            )
            """;

    private void ensureTable(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.executeUpdate(CREATE_TABLE);
        }
    }

    public String reportPost(String postId, String reporter) {
        return report(postId, reporter, null);
    }

    public String reportComment(String postId, String reporter, String commentEntry) {
        if (commentEntry == null) return "Comment not found.";
        return report(postId, reporter, commentEntry);
    }

    private String report(String postId, String reporter, String commentEntry) {
        if (reporter == null || reporter.isBlank()) return "Please log in first.";
        try (Connection conn = DatabaseConfig.getConnection()) {
            ensureTable(conn);
            conn.setAutoCommit(false);
            try {
                String owner;
                String caption;
                List<String> comments;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT username, caption, comments FROM posts WHERE id=? FOR UPDATE")) {
                    ps.setString(1, postId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return "This post is no longer available.";
                        }
                        owner = rs.getString("username");
                        caption = value(rs.getString("caption"));
                        comments = splitComments(rs.getString("comments"));
                    }
                }
                if (!new ProfileProxy().canViewPosts(reporter, owner)) {
                    conn.rollback();
                    return "You cannot report content you are not allowed to view.";
                }

                boolean isComment = commentEntry != null;
                if (isComment && !comments.contains(commentEntry)) {
                    conn.rollback();
                    return "This comment is no longer available.";
                }
                String type = isComment ? "Comment" : "Post";
                String storedContent = isComment ? commentEntry : caption;
                String scanText = storedContent;
                if (isComment) {
                    int separator = storedContent.indexOf(": ");
                    if (separator >= 0) scanText = storedContent.substring(separator + 2);
                }

                final boolean[] newlyQueued = {false};
                ModerationHandler banned = new BannedWordsHandler();
                ModerationHandler spam = new SpamCheckHandler();
                ModerationHandler review = new AdminReviewHandler(() -> {
                    try {
                        newlyQueued[0] = enqueue(conn, postId, owner, reporter, type, storedContent);
                    } catch (SQLException ex) {
                        throw new IllegalStateException("Review queue write failed", ex);
                    }
                });
                banned.setNext(spam);
                spam.setNext(review);

                boolean autoRemove = banned.handle(scanText, type);
                if (autoRemove) {
                    if (isComment) {
                        comments.remove(commentEntry);
                        saveComments(conn, postId, comments);
                        deleteRelatedReports(conn, postId, type, storedContent);
                    } else {
                        deletePost(conn, postId);
                    }
                    conn.commit();
                    return type + " REMOVED by Moderation Chain!";
                }
                conn.commit();
                return newlyQueued[0]
                        ? type + " sent to the post owner's Review Reports."
                        : "This report is already awaiting review.";
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            System.err.println("Report could not be saved: " + e.getClass().getSimpleName());
            return "Report could not be processed. Please try again.";
        }
    }

    /** Called only by AdminReviewHandler, within the same report transaction. */
    private boolean enqueue(Connection conn, String postId, String owner,
                            String reporter, String type, String content) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
                SELECT id FROM moderation_reports
                WHERE post_id=? AND LOWER(reporter)=LOWER(?) AND content_type=?
                  AND BINARY content_text=BINARY ?
                LIMIT 1
                """)) {
            ps.setString(1, postId);
            ps.setString(2, reporter);
            ps.setString(3, type);
            ps.setString(4, content);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return false;
            }
        }
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO moderation_reports(post_id, reporter, content_type, content_text)
                VALUES (?, ?, ?, ?)
                """)) {
            ps.setString(1, postId);
            ps.setString(2, reporter);
            ps.setString(3, type);
            ps.setString(4, content);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO notifications(recipient, message) VALUES (?, ?)")) {
            ps.setString(1, owner);
            ps.setString(2, "@" + reporter + " reported a "
                    + type.toLowerCase(java.util.Locale.ROOT)
                    + " on your post. Open Review Reports.");
            ps.executeUpdate();
        }
        return true;
    }

    /** The join restricts every returned report to the signed-in post owner. */
    public List<ModerationReport> getPendingReports(String owner) throws SQLException {
        List<ModerationReport> reports = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection()) {
            ensureTable(conn);
            try (PreparedStatement ps = conn.prepareStatement("""
                    SELECT r.id, r.post_id, r.reporter, r.content_type, r.content_text, p.caption
                    FROM moderation_reports r JOIN posts p ON p.id=r.post_id
                    WHERE LOWER(p.username)=LOWER(?)
                    ORDER BY r.id DESC
                    """)) {
                ps.setString(1, owner);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        reports.add(new ModerationReport(rs.getLong(1), rs.getString(2),
                                rs.getString(3), rs.getString(4), rs.getString(5),
                                value(rs.getString(6))));
                    }
                }
            }
        }
        return reports;
    }

    /** Rejects attempts to review someone else's reports, even if an ID is known. */
    public boolean resolve(String owner, long reportId, boolean remove) throws SQLException {
        try (Connection conn = DatabaseConfig.getConnection()) {
            ensureTable(conn);
            conn.setAutoCommit(false);
            try {
                String postId;
                String type;
                String content;
                List<String> comments;
                try (PreparedStatement ps = conn.prepareStatement("""
                        SELECT r.post_id, r.content_type, r.content_text, p.comments
                        FROM moderation_reports r JOIN posts p ON p.id=r.post_id
                        WHERE r.id=? AND LOWER(p.username)=LOWER(?)
                        FOR UPDATE
                        """)) {
                    ps.setLong(1, reportId);
                    ps.setString(2, owner);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return false;
                        }
                        postId = rs.getString(1);
                        type = rs.getString(2);
                        content = rs.getString(3);
                        comments = splitComments(rs.getString(4));
                    }
                }

                if (remove) {
                    if ("Post".equals(type)) {
                        deletePost(conn, postId);
                    } else if ("Comment".equals(type)) {
                        if (comments.remove(content)) saveComments(conn, postId, comments);
                        deleteRelatedReports(conn, postId, type, content);
                    } else {
                        conn.rollback();
                        return false;
                    }
                } else {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "DELETE FROM moderation_reports WHERE id=?")) {
                        ps.setLong(1, reportId);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
                return true;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private void saveComments(Connection conn, String postId, List<String> comments)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE posts SET comments=? WHERE id=?")) {
            ps.setString(1, String.join("||", comments));
            ps.setString(2, postId);
            ps.executeUpdate();
        }
    }

    private void deletePost(Connection conn, String postId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM posts WHERE id=?")) {
            ps.setString(1, postId);
            ps.executeUpdate(); // FK clears related pending reports.
        }
    }

    private void deleteRelatedReports(Connection conn, String postId, String type, String content)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
                DELETE FROM moderation_reports WHERE post_id=? AND content_type=?
                    AND BINARY content_text=BINARY ?
                """)) {
            ps.setString(1, postId);
            ps.setString(2, type);
            ps.setString(3, content);
            ps.executeUpdate();
        }
    }

    private List<String> splitComments(String raw) {
        return raw == null || raw.isEmpty()
                ? new ArrayList<>()
                : new ArrayList<>(Arrays.asList(raw.split("\\|\\|")));
    }

    private String value(String s) {
        return s == null ? "" : s;
    }
}
