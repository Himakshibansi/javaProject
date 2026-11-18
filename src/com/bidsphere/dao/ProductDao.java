package com.bidsphere.dao;

import com.bidsphere.exception.DatabaseException;
import com.bidsphere.model.Product;
import com.bidsphere.util.DBConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ProductDao implements Dao<Product> {
    private static final String SELECT = "SELECT p.*, c.name AS category_name FROM products p "
            + "JOIN categories c ON p.category_id = c.id ";

    private Product mapRow(ResultSet rs) throws SQLException {
        return new Product(rs.getInt("id"), rs.getInt("seller_id"), rs.getInt("category_id"),
                rs.getString("category_name"), rs.getString("name"), rs.getString("description"));
    }

    public int insert(int sellerId, int categoryId, String name, String description) {
        String sql = "INSERT INTO products (seller_id, category_id, name, description) VALUES (?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, sellerId);
            ps.setInt(2, categoryId);
            ps.setString(3, name);
            ps.setString(4, description);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not add product", e);
        }
    }

    public void update(Product p) {
        String sql = "UPDATE products SET category_id = ?, name = ?, description = ? WHERE id = ?";
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, p.getCategoryId());
            ps.setString(2, p.getName());
            ps.setString(3, p.getDescription());
            ps.setInt(4, p.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Could not update product", e);
        }
    }

    public void delete(int id) {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM products WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Could not delete product", e);
        }
    }

    @Override
    public Optional<Product> findById(int id) {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(SELECT + "WHERE p.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Product lookup failed", e);
        }
    }

    @Override
    public List<Product> findAll() { return query(SELECT + "ORDER BY p.id", null); }

    public List<Product> findBySeller(int sellerId) { return query(SELECT + "WHERE p.seller_id = ? ORDER BY p.id", sellerId); }

    private List<Product> query(String sql, Integer param) {
        List<Product> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            if (param != null) ps.setInt(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not list products", e);
        }
        return list;
    }

    /** True if this product has ever been put up for auction (then it can't be deleted). */
    public boolean hasAuctions(int productId) {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM auctions WHERE product_id = ?")) {
            ps.setInt(1, productId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not check auctions", e);
        }
    }
}
