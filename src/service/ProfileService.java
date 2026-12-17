package service;

import model.UserProfile;
import java.sql.*;
import java.util.ArrayList;

public class ProfileService {

    public UserProfile getProfile(String username) {
        for (UserProfile p : getAllProfiles()) {
            if (p.getUsername().equalsIgnoreCase(username)) {
                return p;
            }
        }
        return null;
    }

    public boolean saveProfile(UserProfile profile) {

        String sql = """
                INSERT INTO profiles
                (username, full_name, bio, profile_photo, is_private,
                followers, following, pending_requests, blocked_users)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) AS incoming
                ON DUPLICATE KEY UPDATE
                full_name = incoming.full_name,
                bio = incoming.bio,
                profile_photo = incoming.profile_photo,
                is_private = incoming.is_private,
                followers = incoming.followers,
                following = incoming.following,
                pending_requests = incoming.pending_requests,
                blocked_users = incoming.blocked_users
                """;

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, profile.getUsername());
            ps.setString(2, profile.getFullName());
            ps.setString(3, profile.getBio());
            ps.setString(4, profile.getImagePath());
            ps.setBoolean(5, profile.isPrivate());

            ps.setString(6, String.join(";", profile.getFollowers()));
            ps.setString(7, String.join(";", profile.getFollowing()));
            ps.setString(8, String.join(";", profile.getPendingRequests()));
            ps.setString(9, String.join(";", profile.getBlockedUsers()));

            ps.executeUpdate();
            return true;

        } catch (SQLException e) {
            System.err.println("Profile save failed: " + e.getSQLState());
            return false;
        }
    }

    public void deleteProfile(String username) {

        String sql = "DELETE FROM profiles WHERE LOWER(username) = LOWER(?)";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, username);
            ps.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Profile deletion failed: " + e.getSQLState());
        }
    }

    public ArrayList<UserProfile> getAllProfiles() {

        ArrayList<UserProfile> profiles = new ArrayList<>();

        String sql = "SELECT * FROM profiles";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {

                UserProfile p = new UserProfile(
                        rs.getString("username"),
                        rs.getString("full_name"),
                        value(rs.getString("bio")),
                        value(rs.getString("profile_photo"))
                );

                p.setPrivate(rs.getBoolean("is_private"));

                for (String s : splitList(rs.getString("followers")))
                    p.addFollower(s);

                for (String s : splitList(rs.getString("following")))
                    p.addFollowing(s);

                for (String s : splitList(rs.getString("pending_requests")))
                    p.addPendingRequest(s);

                for (String s : splitList(rs.getString("blocked_users")))
                    p.blockUser(s);

                profiles.add(p);
            }

        } catch (SQLException e) {
            System.err.println("Profile loading failed: " + e.getSQLState());
        }

        return profiles;
    }

    private String[] splitList(String str) {
        if (str == null || str.isEmpty()) return new String[0];
        return str.split(";");
    }

    private String value(String str) {
        return str == null ? "" : str;
    }
}