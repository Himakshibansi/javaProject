package com.bidsphere.util;

import com.bidsphere.exception.DatabaseException;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Creates tables from sql/schema.sql and inserts a default admin + categories on first run. */
public final class DatabaseInitializer {
    private DatabaseInitializer() { }

    public static void initialise() {
        try (Connection con = DBConnection.getConnection(); Statement st = con.createStatement()) {
            for (String sql : readStatements("sql/schema.sql")) {
                st.executeUpdate(sql);      // DDL has no user input, so plain Statement is fine here
            }
            seedAdmin(con);
            seedCategories(con);
        } catch (SQLException e) {
            throw new DatabaseException("Database setup failed: " + e.getMessage()
                    + "\nCheck config/db.properties and that MySQL is running.", e);
        }
    }

    private static List<String> readStatements(String file) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().startsWith("--") || line.trim().isEmpty()) continue;
                current.append(line).append('\n');
                if (line.trim().endsWith(";")) {
                    String sql = current.toString().trim();
                    statements.add(sql.substring(0, sql.length() - 1));
                    current.setLength(0);
                }
            }
        } catch (IOException e) {
            throw new DatabaseException("Cannot read " + file, e);
        }
        return statements;
    }

    private static void seedAdmin(Connection con) throws SQLException {
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'")) {
            rs.next();
            if (rs.getInt(1) > 0) return;
        }
        String sql = "INSERT INTO users (username, email, password_hash, role) VALUES (?, ?, ?, 'ADMIN')";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, "admin");
            ps.setString(2, "admin@bidsphere.local");
            ps.setString(3, PasswordUtil.hash("Admin@123"));
            ps.executeUpdate();
        }
        System.out.println("First run: default admin created  ->  username: admin   password: Admin@123");
    }

    private static void seedCategories(Connection con) throws SQLException {
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM categories")) {
            rs.next();
            if (rs.getInt(1) > 0) return;
        }
        try (PreparedStatement ps = con.prepareStatement("INSERT INTO categories (name) VALUES (?)")) {
            for (String name : new String[]{"Electronics", "Fashion", "Home & Garden", "Books", "Vehicles", "Collectibles"}) {
                ps.setString(1, name);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
