package service;

import java.io.*;
import java.sql.*;
import java.util.Base64;
import java.nio.charset.StandardCharsets;

public class DataImporter {

    public static void main(String[] args) {
        try (Connection conn = DatabaseConfig.getConnection()) {

            conn.setAutoCommit(false);

            try {
                for (String table : new String[]{
                        "users", "profiles", "posts", "notifications"}) {

                    try (Statement st = conn.createStatement();
                         ResultSet rs = st.executeQuery(
                                 "SELECT COUNT(*) FROM " + table)) {

                        rs.next();

                        if (rs.getInt(1) > 0) {
                            throw new Exception(
                                    "Database already contains data.");
                        }
                    }
                }

                if (!new File("users.txt").exists()) {
                    throw new Exception("users.txt not found.");
                }

                importUsers(conn);
                importProfiles(conn);
                importPosts(conn);
                importNotifications(conn);

                conn.commit();
                System.out.println("All data imported successfully!");

            } catch (Exception e) {
                conn.rollback();
                throw e;
            }

        } catch (Exception e) {
            System.err.println("Import failed: " + e.getMessage());
        }
    }

    private static void importUsers(Connection conn) throws Exception {
        String sql = """
                INSERT INTO users
                (username, full_name, email, password_hash, cnic)
                VALUES (?, ?, ?, ?, ?)
                """;

        importRows(conn, "users.txt", sql, (ps, p) -> {
            if (p.length != 4 && p.length != 5) {
                throw new Exception("Invalid users.txt format.");
            }

            String cnic = p.length == 5
                    ? p[4].replace("-", "").trim() : "";

            ps.setString(1, p[1]);
            ps.setString(2, p[0]);
            ps.setString(3, p[2]);
            ps.setString(4, PasswordUtil.hashPassword(p[3]));
            ps.setString(5, cnic.isEmpty() ? null : cnic);
        });
    }

    private static void importProfiles(Connection conn) throws Exception {
        String sql = """
                INSERT INTO profiles
                (username, full_name, bio, profile_photo,
                is_private, followers, following, pending_requests,
                blocked_users)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        importRows(conn, "profiles.txt", sql, (ps, p) -> {
            ps.setString(1, decode(p[0]));
            ps.setString(2, decode(p[1]));
            ps.setString(3, decode(p[2]));
            ps.setString(4, decode(p[3]));

            ps.setBoolean(5, p.length >= 9 &&
                    Boolean.parseBoolean(p[4]));

            for (int i = 5; i < 9; i++) {
                ps.setString(i + 1,
                        p.length >= 9 ? decode(p[i]) : "");
            }
        });
    }

    private static void importPosts(Connection conn) throws Exception {
        String sql = """
                INSERT INTO posts
                (id, username, caption, image_paths, has_sepia,
                sticker, liked_by, comments, timestamp_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        importRows(conn, "posts.txt", sql, (ps, p) -> {
            ps.setString(1, decode(p[0]));
            ps.setString(2, decode(p[1]));
            ps.setString(3, decode(p[2]));
            ps.setString(4, decode(p[3]));
            ps.setBoolean(5, Boolean.parseBoolean(p[4]));
            ps.setString(6, decode(p[5]));
            ps.setString(7, decode(p[6]));
            ps.setString(8, decode(p[7]));
            ps.setLong(9, Long.parseLong(p[8]));
        });
    }

    private static void importNotifications(Connection conn) throws Exception {
        String sql = """
                INSERT INTO notifications (recipient, message)
                VALUES (?, ?)
                """;

        importRows(conn, "notifications.txt", sql, (ps, p) -> {
            ps.setString(1, decode(p[0]));
            ps.setString(2, decode(p[1]));
        });
    }

    private static void importRows(
            Connection conn, String fileName,
            String sql, RowBinder binder) throws Exception {

        if (!new File(fileName).exists()) {
            System.out.println(fileName + " not found. Skipped.");
            return;
        }

        try (BufferedReader reader =
                     new BufferedReader(new FileReader(fileName));
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String line;
            int count = 0;

            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;

                binder.bind(ps, line.split(",", -1));
                ps.executeUpdate();
                count++;
            }

            System.out.println(fileName + ": " + count + " imported");
        }
    }

    private static String decode(String value) {
        try {
            return new String(
                    Base64.getDecoder().decode(value),
                    StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    private interface RowBinder {
        void bind(PreparedStatement ps, String[] data)
                throws Exception;
    }
}