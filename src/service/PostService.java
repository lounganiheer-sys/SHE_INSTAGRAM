package service;

import model.*;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;

public class PostService {

    private final ModerationReviewService moderationService = new ModerationReviewService();

    public String reportPost(String postId, String reporter) {
        return moderationService.reportPost(postId, reporter);
    }

    public String reportComment(String postId, String reporter, String commentEntry) {
        return moderationService.reportComment(postId, reporter, commentEntry);
    }

    public boolean containsBannedWord(String text) {
        ModerationHandler banned = new BannedWordsHandler();
        return banned.handle(text, "Comment");
    }

    public void createPost(Post post, boolean hasSepia, String sticker) {

        Post finalPost = post;

        if (hasSepia) finalPost = new SepiaFilter(finalPost);

        if (sticker != null && !sticker.isEmpty()
                && !sticker.equals("None")) {
            finalPost = new StickerDecorator(finalPost, sticker);
        }

        String sql = """
                INSERT INTO posts
                (id, username, caption, image_paths, has_sepia,
                sticker, liked_by, comments, timestamp_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, finalPost.getId());
            ps.setString(2, finalPost.getUsername());
            ps.setString(3, finalPost.getCaption());
            ps.setString(4, String.join(";", finalPost.getImagePaths()));
            ps.setBoolean(5, hasSepia);
            ps.setString(6, sticker == null || sticker.isEmpty()
                    ? "None" : sticker);
            ps.setString(7, "");
            ps.setString(8, "");
            ps.setLong(9, finalPost.getTimestamp());

            ps.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Post creation failed: " + e.getSQLState());
            return;
        }

        new NotificationService().notifyFollowersNewPost(
                finalPost.getUsername(), finalPost.getCaption());
    }

    public void toggleLike(String postId, String likerUsername) {

        boolean[] added = {false};

        PostRecord record = updatePost(postId, r -> {

            if (r.likedBy.contains(likerUsername)) {
                r.likedBy.remove(likerUsername);
            } else {
                r.likedBy.add(likerUsername);
                added[0] = true;
            }
        });

        if (record != null && added[0]) {
            new NotificationService().notifyLike(
                    record.username, likerUsername);
        }
    }

    public boolean hasUserLiked(String postId, String username) {

        String sql = "SELECT liked_by FROM posts WHERE id = ?";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, postId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return parseLikes(rs.getString("liked_by"))
                            .contains(username);
                }
            }

        } catch (SQLException e) {
            System.err.println("Like loading failed: " + e.getSQLState());
        }

        return false;
    }

    public void addComment(
            String postId, String commenterUsername, String commentText) {

        PostRecord record = updatePost(postId,
                r -> r.comments.add(commenterUsername + ": " + commentText));

        if (record != null) {
            new NotificationService().notifyComment(
                    record.username, commenterUsername);
        }
    }

    public void removeComment(String postId, String commentEntry) {
        updatePost(postId, r -> r.comments.remove(commentEntry));
    }

    public void deletePost(String postId) {

        String sql = "DELETE FROM posts WHERE id = ?";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, postId);
            ps.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Post deletion failed: " + e.getSQLState());
        }
    }

    public List<Post> getFeedForUser(String viewerUsername) {

        ProfileService profileService = new ProfileService();
        ProfileProxy proxy = new ProfileProxy();

        UserProfile viewerProfile = profileService.getProfile(viewerUsername);

        List<String> following = viewerProfile != null
                ? viewerProfile.getFollowing() : new ArrayList<>();

        List<Post> feed = new ArrayList<>();

        for (PostRecord r : loadAllRecords()) {

            boolean isOwn = r.username.equalsIgnoreCase(viewerUsername);
            boolean isFollowed = following.contains(r.username);

            if ((isOwn || isFollowed)
                    && proxy.canViewPosts(viewerUsername, r.username)) {
                feed.add(buildPostObject(r));
            }
        }

        return feed;
    }

    public List<Post> getPostsByUser(String targetUsername) {

        List<Post> userPosts = new ArrayList<>();

        for (PostRecord r : loadAllRecords()) {
            if (r.username.equalsIgnoreCase(targetUsername)) {
                userPosts.add(buildPostObject(r));
            }
        }

        return userPosts;
    }

    private Post buildPostObject(PostRecord r) {

        List<String> imgs = r.imagePaths.isEmpty()
                ? new ArrayList<>()
                : Arrays.asList(r.imagePaths.split(";"));

        Post p;

        if (imgs.size() > 1) {

            p = new CarouselPost(
                    r.id, r.username, r.caption, imgs, r.timestamp);

        } else {

            p = new PhotoPost(
                    r.id, r.username, r.caption,
                    imgs.isEmpty() ? "" : imgs.get(0), r.timestamp);
        }

        for (int i = 0; i < r.likedBy.size(); i++) {
            p.addLike();
        }

        for (String c : r.comments) p.addComment(c);

        if (r.hasSepia) p = new SepiaFilter(p);

        if (r.sticker != null && !r.sticker.equals("None")) {
            p = new StickerDecorator(p, r.sticker);
        }

        return p;
    }

    private List<PostRecord> loadAllRecords() {

        List<PostRecord> records = new ArrayList<>();

        String sql = "SELECT * FROM posts ORDER BY timestamp_ms DESC";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                records.add(readRecord(rs));
            }

        } catch (SQLException e) {
            System.err.println("Post loading failed: " + e.getSQLState());
        }

        return records;
    }

    private PostRecord updatePost(
            String postId, Consumer<PostRecord> change) {

        try (Connection conn = DatabaseConfig.getConnection()) {

            conn.setAutoCommit(false);

            try {

                PostRecord r;

                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT * FROM posts WHERE id = ? FOR UPDATE")) {

                    ps.setString(1, postId);

                    try (ResultSet rs = ps.executeQuery()) {

                        if (!rs.next()) {
                            conn.rollback();
                            return null;
                        }

                        r = readRecord(rs);
                    }
                }

                change.accept(r);

                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE posts SET liked_by = ?, comments = ? WHERE id = ?")) {

                    ps.setString(1, String.join(";", r.likedBy));
                    ps.setString(2, String.join("||", r.comments));
                    ps.setString(3, postId);

                    ps.executeUpdate();
                }

                conn.commit();
                return r;

            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }

        } catch (SQLException e) {
            System.err.println("Post update failed: " + e.getSQLState());
            return null;
        }
    }

    private PostRecord readRecord(ResultSet rs) throws SQLException {

        String rawComments = value(rs.getString("comments"));

        List<String> comments = rawComments.isEmpty()
                ? new ArrayList<>()
                : new ArrayList<>(Arrays.asList(rawComments.split("\\|\\|")));

        String sticker = value(rs.getString("sticker"));

        return new PostRecord(
                rs.getString("id"),
                rs.getString("username"),
                value(rs.getString("caption")),
                value(rs.getString("image_paths")),
                rs.getBoolean("has_sepia"),
                sticker.isEmpty() ? "None" : sticker,
                parseLikes(rs.getString("liked_by")),
                comments,
                rs.getLong("timestamp_ms")
        );
    }

    private List<String> parseLikes(String raw) {

        if (raw == null || raw.isEmpty() || raw.matches("\\d+"))
            return new ArrayList<>();

        return new ArrayList<>(Arrays.asList(raw.split(";")));
    }

    private String value(String s) {
        return s == null ? "" : s;
    }

    private static class PostRecord {

        String id, username, caption, imagePaths, sticker;
        boolean hasSepia;
        List<String> likedBy;
        List<String> comments;
        long timestamp;

        PostRecord(String id, String username, String caption,
                   String imagePaths, boolean hasSepia, String sticker,
                   List<String> likedBy, List<String> comments,
                   long timestamp) {

            this.id = id;
            this.username = username;
            this.caption = caption;
            this.imagePaths = imagePaths;
            this.hasSepia = hasSepia;
            this.sticker = sticker;
            this.likedBy = likedBy;
            this.comments = comments;
            this.timestamp = timestamp;
        }
    }
}