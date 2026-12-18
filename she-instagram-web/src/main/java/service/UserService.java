package service;

import model.User;
import java.sql.*;
import java.util.ArrayList;

public class UserService {

    public boolean isValidFemaleCnic(String cnic) {
        if (cnic == null) return false;

        String digitsOnly = cnic.replaceAll("-", "").trim();

        if (!digitsOnly.matches("\\d{13}")) return false;

        int lastDigit = Character.getNumericValue(digitsOnly.charAt(12));
        return lastDigit % 2 == 0;
    }

    public User getUserByUsername(String username) {
        for (User user : getAllUsers()) {
            if (user.getUsername().equalsIgnoreCase(username)) {
                return user;
            }
        }
        return null;
    }

    public boolean registerUser(User user) {
        if (!isValidFemaleCnic(user.getCnic())) return false;

        String cnic = user.getCnic().replaceAll("-", "").trim();

        String checkSql = """
                SELECT username FROM users
                WHERE LOWER(username) = LOWER(?)
                OR LOWER(email) = LOWER(?) OR cnic = ?
                """;

        String insertSql = """
                INSERT INTO users
                (username, full_name, email, password_hash, cnic)
                VALUES (?, ?, ?, ?, ?)
                """;

        try (Connection conn = DatabaseConfig.getConnection()) {

            try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
                ps.setString(1, user.getUsername());
                ps.setString(2, user.getEmail());
                ps.setString(3, cnic);

                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return false;
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {

                ps.setString(1, user.getUsername());
                ps.setString(2, user.getFullName());
                ps.setString(3, user.getEmail());
                ps.setString(4, PasswordUtil.hashPassword(user.getPassword()));
                ps.setString(5, cnic);

                return ps.executeUpdate() > 0;
            }

        } catch (SQLException e) {
            System.err.println("Registration failed: " + e.getSQLState());
            return false;
        }
    }

    public String authenticateAndGetUsername(
            String identifier, String password) {

        if (identifier == null || password == null) return null;

        String cleanId = identifier.trim();

        String sql = """
                SELECT username, password_hash FROM users
                WHERE LOWER(username) = LOWER(?)
                OR LOWER(email) = LOWER(?) OR cnic = ?
                """;

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, cleanId);
            ps.setString(2, cleanId);
            ps.setString(3, cleanId.replaceAll("-", ""));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (PasswordUtil.verifyPassword(
                            password, rs.getString("password_hash"))) {

                        return rs.getString("username");
                    }
                }
            }

        } catch (SQLException e) {
            System.err.println("Login failed: " + e.getSQLState());
        }

        return null;
    }

    public boolean resetPassword(
            String email, String cnic, String newPassword) {

        if (email == null || cnic == null || newPassword == null)
            return false;

        String cleanCnic = cnic.replaceAll("-", "").trim();

        if (!cleanCnic.matches("\\d{13}") || newPassword.isEmpty())
            return false;

        String sql = """
                UPDATE users SET password_hash = ?
                WHERE LOWER(email) = LOWER(?) AND cnic = ?
                """;

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, PasswordUtil.hashPassword(newPassword));
            ps.setString(2, email.trim());
            ps.setString(3, cleanCnic);

            return ps.executeUpdate() > 0;

        } catch (SQLException e) {
            System.err.println("Password reset failed: " + e.getSQLState());
            return false;
        }
    }

    public boolean deleteUserAccount(String username) {

        String sql = "DELETE FROM users WHERE LOWER(username) = LOWER(?)";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, username);

            return ps.executeUpdate() > 0;

        } catch (SQLException e) {
            System.err.println("Delete failed: " + e.getSQLState());
            return false;
        }
    }

    public ArrayList<User> getAllUsers() {

        ArrayList<User> users = new ArrayList<>();

        String sql = "SELECT * FROM users";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {

                String cnic = rs.getString("cnic");

                users.add(new User(
                        rs.getString("full_name"),
                        rs.getString("username"),
                        rs.getString("email"),
                        rs.getString("password_hash"),
                        cnic == null ? "" : cnic
                ));
            }

        } catch (SQLException e) {
            System.err.println("Could not load users: " + e.getSQLState());
        }

        return users;
    }
}