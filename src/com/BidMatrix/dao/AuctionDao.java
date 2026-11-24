package com.BidMatrix.dao;

import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.model.Auction;
import com.BidMatrix.model.AuctionStatus;
import com.BidMatrix.util.DBConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class AuctionDao implements Dao<Auction> {
    private static final String SELECT =
            "SELECT a.*, p.name AS product_name, p.seller_id, c.name AS category_name, "
          + "s.username AS seller_name, h.username AS highest_bidder_name "
          + "FROM auctions a JOIN products p ON a.product_id = p.id "
          + "JOIN categories c ON p.category_id = c.id "
          + "JOIN users s ON p.seller_id = s.id "
          + "LEFT JOIN users h ON a.highest_bidder_id = h.id ";

    private Auction mapRow(ResultSet rs) throws SQLException {
        return new Auction(rs.getInt("id"), rs.getInt("product_id"), rs.getString("product_name"),
                rs.getString("category_name"), rs.getInt("seller_id"), rs.getString("seller_name"),
                rs.getLong("starting_price"), rs.getLong("min_increment"),
                rs.getTimestamp("start_time").toLocalDateTime(), rs.getTimestamp("end_time").toLocalDateTime(),
                AuctionStatus.valueOf(rs.getString("status")),
                rs.getLong("highest_bid"),                 // NULL becomes 0
                rs.getInt("highest_bidder_id"),            // NULL becomes 0
                rs.getString("highest_bidder_name"));
    }

    public int insert(int productId, long startingPrice, long minIncrement,
                      LocalDateTime start, LocalDateTime end, AuctionStatus status) {
        String sql = "INSERT INTO auctions (product_id, starting_price, min_increment, start_time, end_time, status) "
                   + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, productId);
            ps.setLong(2, startingPrice);
            ps.setLong(3, minIncrement);
            ps.setTimestamp(4, Timestamp.valueOf(start));
            ps.setTimestamp(5, Timestamp.valueOf(end));
            ps.setString(6, status.name());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not create auction", e);
        }
    }

    @Override
    public Optional<Auction> findById(int id) {
        List<Auction> list = query(SELECT + "WHERE a.id = ?", id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    @Override
    public List<Auction> findAll() { return query(SELECT + "ORDER BY a.id DESC", null); }

    public List<Auction> findByStatus(AuctionStatus status) {
        List<Auction> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(SELECT + "WHERE a.status = ? ORDER BY a.end_time")) {
            ps.setString(1, status.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not list auctions", e);
        }
        return list;
    }

    public List<Auction> findBySeller(int sellerId) { return query(SELECT + "WHERE p.seller_id = ? ORDER BY a.id DESC", sellerId); }

    private List<Auction> query(String sql, Integer param) {
        List<Auction> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            if (param != null) ps.setInt(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not read auctions", e);
        }
        return list;
    }

    /** True if the product already has a scheduled or running auction. */
    public boolean hasOpenAuction(int productId) {
        String sql = "SELECT COUNT(*) FROM auctions WHERE product_id = ? AND status IN ('SCHEDULED','ACTIVE')";
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, productId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not check auctions", e);
        }
    }

    public void updateStatus(int auctionId, AuctionStatus status) {
        try (Connection con = DBConnection.getConnection()) {
            updateStatus(con, auctionId, status);
        } catch (SQLException e) {
            throw new DatabaseException("Could not update auction status", e);
        }
    }

    // ---- Methods below take a Connection so a SERVICE can group them into one TRANSACTION ----

    /**
     * Locks the auction row using SELECT * FROM auctions WHERE id = ? FOR UPDATE.
     * Guarantees that concurrent transactions across any number of processes/terminals
     * wait for each other and read the latest committed state.
     */
    public Optional<Auction> findByIdForUpdate(Connection con, int id) throws SQLException {
        String lockSql = "SELECT * FROM auctions WHERE id = ? FOR UPDATE";
        try (PreparedStatement lockPs = con.prepareStatement(lockSql)) {
            lockPs.setInt(1, id);
            try (ResultSet rs = lockPs.executeQuery()) {
                if (!rs.next()) return Optional.empty();
            }
        }

        String sql = SELECT + "WHERE a.id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapRow(rs));
            }
        }
        return Optional.empty();
    }

    public Optional<Auction> findById(Connection con, int id) throws SQLException {
        String sql = SELECT + "WHERE a.id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapRow(rs));
            }
        }
        return Optional.empty();
    }

    public void updateStatus(Connection con, int auctionId, AuctionStatus status) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("UPDATE auctions SET status = ? WHERE id = ?")) {
            ps.setString(1, status.name());
            ps.setInt(2, auctionId);
            ps.executeUpdate();
        }
    }

    /**
     * Conditional update = second line of defence behind the transaction lock:
     * it only succeeds if the auction is ACTIVE and the new amount really is higher.
     */
    public boolean updateHighestBid(Connection con, int auctionId, long amount, int bidderId) throws SQLException {
        String sql = "UPDATE auctions SET highest_bid = ?, highest_bidder_id = ? "
                   + "WHERE id = ? AND status = 'ACTIVE' AND (highest_bid IS NULL OR highest_bid < ?)";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, amount);
            ps.setInt(2, bidderId);
            ps.setInt(3, auctionId);
            ps.setLong(4, amount);
            return ps.executeUpdate() == 1;
        }
    }

    public void delete(Connection con, int auctionId) throws SQLException {
        String sql = "DELETE FROM auctions WHERE id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, auctionId);
            ps.executeUpdate();
        }
    }
}
