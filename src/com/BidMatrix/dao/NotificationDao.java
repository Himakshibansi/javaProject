package com.BidMatrix.dao;

import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.util.DBConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Data access object for notifications table.
 * Enables users on different terminals/processes to receive notifications.
 */
public class NotificationDao {

    public void insert(int userId, String message) {
        String sql = "INSERT INTO notifications (user_id, message, is_read) VALUES (?, ?, FALSE)";
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, message);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Could not persist notification for user #" + userId + ": " + e.getMessage());
        }
    }

    public int countUnread(int userId) {
        String sql = "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = FALSE";
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) {
            // fallback gracefully
        }
        return 0;
    }

    public List<String> findUnread(int userId) {
        List<String> list = new ArrayList<>();
        String sql = "SELECT message FROM notifications WHERE user_id = ? AND is_read = FALSE ORDER BY id ASC";
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(rs.getString("message"));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not read notifications", e);
        }
        return list;
    }

    public void markAllRead(int userId) {
        String sql = "UPDATE notifications SET is_read = TRUE WHERE user_id = ? AND is_read = FALSE";
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Could not mark notifications read: " + e.getMessage());
        }
    }
}
