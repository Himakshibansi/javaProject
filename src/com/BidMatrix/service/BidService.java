package com.BidMatrix.service;

import com.BidMatrix.concurrency.LiveAuction;
import com.BidMatrix.dao.AuctionDao;
import com.BidMatrix.dao.BidDao;
import com.BidMatrix.dao.UserDao;
import com.BidMatrix.exception.BidRejectedException;
import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.model.Auction;
import com.BidMatrix.model.AuctionStatus;
import com.BidMatrix.model.Bid;
import com.BidMatrix.model.User;
import com.BidMatrix.util.DBConnection;
import com.BidMatrix.util.Formatter;
import com.BidMatrix.util.Validator;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public class BidService {
    private final AuctionService auctionService;
    private final AuctionDao auctionDao;
    private final BidDao bidDao;
    private final UserDao userDao;
    private final NotificationService notifications;

    public BidService(AuctionService auctionService, AuctionDao auctionDao, BidDao bidDao,
                      UserDao userDao, NotificationService notifications) {
        this.auctionService = auctionService;
        this.auctionDao = auctionDao;
        this.bidDao = bidDao;
        this.userDao = userDao;
        this.notifications = notifications;
    }

    /**
     * Places a bid using database row-level locking (SELECT ... FOR UPDATE) as the single source of truth.
     * Ensures atomic validation and updates across concurrent threads and separate JVM processes.
     */
    public void placeBid(int bidderId, int auctionId, long amount) throws BidRejectedException {
        Validator.positiveAmount(amount, "Bid amount");
        User bidder = userDao.findById(bidderId).orElseThrow(() -> new BidRejectedException("Unknown user."));
        if (!bidder.isActive()) throw new BidRejectedException("Your account is deactivated.");

        LiveAuction live = auctionService.findLive(auctionId)
                .orElseThrow(() -> new BidRejectedException("Auction #" + auctionId + " is not running."));

        final int[] outbidUserHolder = new int[1];
        final int[] sellerIdHolder = new int[1];
        final String[] productNameHolder = new String[1];

        // Coordinate with LiveAuction monitor lock, executing the authoritative MySQL transaction inside
        live.placeBid(bidderId, amount, () -> {
            executeBidTransaction(bidderId, auctionId, amount, outbidUserHolder, sellerIdHolder, productNameHolder);
        });

        // Notifications sent strictly after the transaction successfully commits
        int outbidUser = outbidUserHolder[0];
        int sellerId = sellerIdHolder[0];
        String product = productNameHolder[0] != null ? productNameHolder[0] : "auction #" + auctionId;

        if (outbidUser != 0 && outbidUser != bidderId) {
            notifications.publish(outbidUser, "You were OUTBID on #" + auctionId + " (" + product + "). New highest: "
                    + Formatter.money(amount) + " by " + bidder.getUsername() + ".");
        }
        if (sellerId != 0 && sellerId != bidderId) {
            notifications.publish(sellerId, "New bid on #" + auctionId + " (" + product + "): "
                    + Formatter.money(amount) + " by " + bidder.getUsername() + ".");
        }
    }

    /**
     * Executes the bid transaction with row-level locking:
     * STEP 1: Set autoCommit(false)
     * STEP 2: Lock auction row (SELECT * FROM auctions WHERE id = ? FOR UPDATE)
     * STEP 3: Fetch latest auction information directly from database
     * STEP 4: Validate bid using latest database values
     * STEP 5: If valid: insert new bid into bids and update highest_bid / highest_bidder_id
     * STEP 6: Commit transaction
     * STEP 7: Rollback on any failure
     */
    private void executeBidTransaction(int bidderId, int auctionId, long amount,
                                       int[] outbidUserHolder, int[] sellerIdHolder, String[] productNameHolder)
            throws SQLException, BidRejectedException {
        LocalDateTime now = LocalDateTime.now();
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                // STEP 2 & 3: Lock auction row and read latest DB state
                Auction a = auctionDao.findByIdForUpdate(con, auctionId)
                        .orElseThrow(() -> new BidRejectedException("Auction #" + auctionId + " does not exist."));

                outbidUserHolder[0] = a.getHighestBidderId();
                sellerIdHolder[0] = a.getSellerId();
                productNameHolder[0] = a.getProductName();

                // STEP 4: Validate against latest database values
                if (a.getStatus() != AuctionStatus.ACTIVE) {
                    throw new BidRejectedException("This auction is not active (status: " + a.getStatus() + ").");
                }
                if (now.isAfter(a.getEndTime())) {
                    throw new BidRejectedException("This auction has ended.");
                }
                if (bidderId == a.getSellerId()) {
                    throw new BidRejectedException("Sellers cannot bid on their own auction.");
                }
                if (bidderId == a.getHighestBidderId()) {
                    throw new BidRejectedException("You are already the highest bidder.");
                }
                // Explain why is it used
                long minAllowed = a.getMinimumNextBid();
                if (amount < minAllowed) {
                    throw new BidRejectedException("Bid too low. Minimum allowed right now is " + minAllowed + ".");
                }

                // STEP 5: If validation succeeds: insert bid and update auctions in the same transaction
                bidDao.insert(con, auctionId, bidderId, amount, now);
                if (!auctionDao.updateHighestBid(con, auctionId, amount, bidderId)) {
                    throw new BidRejectedException("Auction state changed; bid not accepted.");
                }

                // STEP 6: Commit transaction
                con.commit();
            } catch (SQLException | BidRejectedException e) {
                // STEP 7: If any operation fails: rollback
                try {
                    con.rollback();
                } catch (SQLException rollbackEx) {
                    // ignore rollback failure
                }
                throw e;
            }
        }
    }

    /** 0 means the auction is not running. Fetches the latest state from MySQL. */
    public long getMinimumNextBid(int auctionId) {
        Optional<Auction> opt = auctionDao.findById(auctionId);
        if (opt.isEmpty() || opt.get().getStatus() != AuctionStatus.ACTIVE
                || opt.get().getEndTime().isBefore(LocalDateTime.now())) {
            return 0L;
        }
        Auction a = opt.get();
        auctionService.findLive(auctionId).ifPresent(l -> l.refreshFrom(a));
        return a.getMinimumNextBid();
    }

    public List<Bid> historyOf(int bidderId) { return bidDao.findByBidder(bidderId); }
}
