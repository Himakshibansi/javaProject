package com.BidMatrix.dao;

import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.model.Admin;
import com.BidMatrix.model.Bidder;
import com.BidMatrix.model.Role;
import com.BidMatrix.model.Seller;
import com.BidMatrix.model.User;
import com.BidMatrix.util.DBConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserDao implements Dao<User> {

    /** Turns one database row into the right subclass (polymorphism in action). */
    private User mapRow(ResultSet rs) throws SQLException {
        int id = rs.getInt("id");
        String name = rs.getString("username");
        String email = rs.getString("email");
        String hash = rs.getString("password_hash");
        boolean active = rs.getBoolean("active");
        switch (Role.valueOf(rs.getString("role"))) {
            case ADMIN:  return new Admin(id, name, email, hash, active);
            case SELLER: return new Seller(id, name, email, hash, active);
            default:     return new Bidder(id, name, email, hash, active);
        }
    }

    public int insert(String username, String email, String passwordHash, Role role) {
        String sql = "INSERT INTO users (username, email, password_hash, role) VALUES (?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, username);
            ps.setString(2, email);
            ps.setString(3, passwordHash);
            ps.setString(4, role.name());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not create user", e);
        }
    }

    @Override
    public Optional<User> findById(int id) {
        return queryOne("SELECT * FROM users WHERE id = ?", String.valueOf(id));
    }

    public Optional<User> findByUsername(String username) {
        return queryOne("SELECT * FROM users WHERE username = ?", username);
    }

    public boolean emailExists(String email) {
        return queryOne("SELECT * FROM users WHERE email = ?", email).isPresent();
    }

    private Optional<User> queryOne(String sql, String param) {
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("User lookup failed", e);
        }
    }

    @Override
    public List<User> findAll() {
        List<User> users = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM users ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) users.add(mapRow(rs));
        } catch (SQLException e) {
            throw new DatabaseException("Could not list users", e);
        }
        return users;
    }

    public void updateProfile(int id, String email, String passwordHash) {
        String sql = "UPDATE users SET email = ?, password_hash = ? WHERE id = ?";
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, email);
            ps.setString(2, passwordHash);
            ps.setInt(3, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Could not update profile", e);
        }
    }

    public void setActive(int id, boolean active) {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE users SET active = ? WHERE id = ?")) {
            ps.setBoolean(1, active);
            ps.setInt(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Could not change user status", e);
        }
    }

    public void delete(int id) {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM users WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Could not delete user", e);
        }
    }
}
