package com.BidMatrix.dao;

import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.model.Bid;
import com.BidMatrix.util.DBConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class BidDao {
    private static final String SELECT =
            "SELECT b.*, u.username AS bidder_name, p.name AS product_name FROM bids b "
          + "JOIN users u ON b.bidder_id = u.id "
          + "JOIN auctions a ON b.auction_id = a.id "
          + "JOIN products p ON a.product_id = p.id ";

    private Bid mapRow(ResultSet rs) throws SQLException {
        return new Bid(rs.getInt("id"), rs.getInt("auction_id"), rs.getString("product_name"),
                rs.getInt("bidder_id"), rs.getString("bidder_name"), rs.getLong("amount"),
                rs.getTimestamp("placed_at").toLocalDateTime());
    }

    public void insert(Connection con, int auctionId, int bidderId, long amount, LocalDateTime placedAt) throws SQLException {
        String sql = "INSERT INTO bids (auction_id, bidder_id, amount, placed_at) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, auctionId);
            ps.setInt(2, bidderId);
            ps.setLong(3, amount);
            ps.setTimestamp(4, Timestamp.valueOf(placedAt));
            ps.executeUpdate();
        }
    }

    public List<Bid> findByAuction(int auctionId) { return query(SELECT + "WHERE b.auction_id = ? ORDER BY b.amount DESC", auctionId); }

    public int countByAuction(Connection con, int auctionId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM bids WHERE auction_id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, auctionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        return 0;
    }

    public List<Bid> findByBidder(int bidderId) { return query(SELECT + "WHERE b.bidder_id = ? ORDER BY b.placed_at DESC", bidderId); }

    private List<Bid> query(String sql, int param) {
        List<Bid> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not read bids", e);
        }
        return list;
    }

    public List<Bid> findAll() {
        List<Bid> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(SELECT + "ORDER BY b.placed_at");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            throw new DatabaseException("Could not read bids", e);
        }
        return list;
    }
}
