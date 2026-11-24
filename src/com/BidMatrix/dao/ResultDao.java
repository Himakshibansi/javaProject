package com.BidMatrix.dao;

import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.model.AuctionResult;
import com.BidMatrix.util.DBConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ResultDao {
    private static final String SELECT =
            "SELECT r.*, p.name AS product_name, s.username AS seller_name, w.username AS winner_name "
          + "FROM auction_results r JOIN auctions a ON r.auction_id = a.id "
          + "JOIN products p ON a.product_id = p.id JOIN users s ON p.seller_id = s.id "
          + "LEFT JOIN users w ON r.winner_id = w.id ";

    private AuctionResult mapRow(ResultSet rs) throws SQLException {
        return new AuctionResult(rs.getInt("auction_id"), rs.getString("product_name"), rs.getString("seller_name"),
                rs.getInt("winner_id"), rs.getString("winner_name"), rs.getLong("winning_amount"),
                rs.getTimestamp("closed_at").toLocalDateTime());
    }

    /** winnerId == 0 means "no bids, no winner" and is stored as NULL. */
    public void insert(Connection con, int auctionId, int winnerId, long amount, LocalDateTime closedAt) throws SQLException {
        String sql = "INSERT INTO auction_results (auction_id, winner_id, winning_amount, closed_at) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, auctionId);
            if (winnerId == 0) {
                ps.setNull(2, java.sql.Types.INTEGER);
                ps.setNull(3, java.sql.Types.BIGINT);
            } else {
                ps.setInt(2, winnerId);
                ps.setLong(3, amount);
            }
            ps.setTimestamp(4, Timestamp.valueOf(closedAt));
            ps.executeUpdate();
        }
    }

    public Optional<AuctionResult> findByAuction(int auctionId) {
        List<AuctionResult> list = query(SELECT + "WHERE r.auction_id = ?", auctionId);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public void deleteByAuction(Connection con, int auctionId) throws SQLException {
        String sql = "DELETE FROM auction_results WHERE auction_id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, auctionId);
            ps.executeUpdate();
        }
    }

    public List<AuctionResult> findWonBy(int bidderId) { return query(SELECT + "WHERE r.winner_id = ? ORDER BY r.closed_at DESC", bidderId); }

    public List<AuctionResult> findBySeller(int sellerId) { return query(SELECT + "WHERE p.seller_id = ? ORDER BY r.closed_at DESC", sellerId); }

    public List<AuctionResult> findAll() { return query(SELECT + "ORDER BY r.closed_at DESC", null); }

    private List<AuctionResult> query(String sql, Integer param) {
        List<AuctionResult> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            if (param != null) ps.setInt(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not read results", e);
        }
        return list;
    }
}
