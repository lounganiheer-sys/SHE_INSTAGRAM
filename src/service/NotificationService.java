package service;

import model.FollowNotification;
import model.LikeNotification;
import model.Notification;
import model.UserProfile;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class NotificationService {

    public void notifyFollowersNewPost(String authorUsername, String caption) {

        ProfileService profileService = new ProfileService();
        UserProfile profile = profileService.getProfile(authorUsername);

        if (profile != null) {
            for (String follower : profile.getFollowers()) {
                saveRawNotification(follower,
                        "@" + authorUsername + " shared a new post: " + caption);
            }
        }
    }

    public void notifyPostOwner(Notification notification) {
        if (!notification.getRecipient().equalsIgnoreCase(
                notification.getMessage())) {

            saveRawNotification(
                    notification.getRecipient(),
                    notification.getMessage());
        }
    }

    public void notifyLike(String postOwner, String liker) {

        if (!postOwner.equalsIgnoreCase(liker)) {
            Notification n = new LikeNotification(postOwner, liker);
            saveRawNotification(n.getRecipient(), n.getMessage());
        }
    }
    public void notifyComment(String postOwner, String commenter) {
        if (!postOwner.equalsIgnoreCase(commenter)) {
            saveRawNotification(postOwner,
                    "@" + commenter + " commented on your post.");
        }
    }

    public void notifyFollow(
            String targetUser, String follower, boolean isRequest) {

        Notification n = new FollowNotification(
                targetUser, follower, isRequest);

        saveRawNotification(n.getRecipient(), n.getMessage());
    }

    public List<String> getNotificationsForUser(String username) {

        List<String> list = new ArrayList<>();

        String sql = """
                SELECT message FROM notifications
                WHERE LOWER(recipient) = LOWER(?)
                ORDER BY id DESC
                """;

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, username);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(rs.getString("message"));
                }
            }

        } catch (SQLException e) {
            System.err.println("Notification loading failed: " + e.getSQLState());
        }

        return list;
    }

    private void saveRawNotification(String recipient, String message) {

        String sql = """
                INSERT INTO notifications (recipient, message)
                VALUES (?, ?)
                """;

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, recipient);
            ps.setString(2, message);

            ps.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Notification save failed: " + e.getSQLState());
        }
    }
}