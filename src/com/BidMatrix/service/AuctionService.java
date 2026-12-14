package com.BidMatrix.service;

import com.BidMatrix.concurrency.AuctionManager;
import com.BidMatrix.concurrency.AuctionScheduler;
import com.BidMatrix.concurrency.LiveAuction;
import com.BidMatrix.dao.AuctionDao;
import com.BidMatrix.dao.BidDao;
import com.BidMatrix.dao.ProductDao;
import com.BidMatrix.dao.ResultDao;
import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.exception.ValidationException;
import com.BidMatrix.model.Auction;
import com.BidMatrix.model.AuctionResult;
import com.BidMatrix.model.AuctionStatus;
import com.BidMatrix.model.Bid;
import com.BidMatrix.model.Product;
import com.BidMatrix.util.DBConnection;
import com.BidMatrix.util.Formatter;
import com.BidMatrix.util.TransactionRunner;
import com.BidMatrix.util.Validator;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

/** Auction life-cycle: create -> (scheduled) -> active -> closed / cancelled. */
public class AuctionService {
    private static final String SUMMARY_DIR = "data/summaries";

    private final AuctionDao auctionDao;
    private final ProductDao productDao;
    private final BidDao bidDao;
    private final ResultDao resultDao;
    private final AuctionManager manager;
    private final AuctionScheduler scheduler;
    private final NotificationService notifications;

    public AuctionService(AuctionDao auctionDao, ProductDao productDao, BidDao bidDao, ResultDao resultDao,
                          AuctionManager manager, AuctionScheduler scheduler, NotificationService notifications) {
        this.auctionDao = auctionDao;
        this.productDao = productDao;
        this.bidDao = bidDao;
        this.resultDao = resultDao;
        this.manager = manager;
        this.scheduler = scheduler;
        this.notifications = notifications;
    }

    // ------------------------------------------------------------------ create / start-up

    public Auction createAuction(int sellerId, int productId, long startingPrice, long minIncrement,
                                 LocalDateTime start, LocalDateTime end) {
        Validator.positiveAmount(startingPrice, "Starting price");
        Validator.positiveAmount(minIncrement, "Minimum increment");
        if (!end.isAfter(start)) throw new ValidationException("End time must be after start time.");
        if (!end.isAfter(LocalDateTime.now())) throw new ValidationException("End time must be in the future.");
        Product product = productDao.findById(productId).orElseThrow(() -> new ValidationException("No such product."));
        if (product.getSellerId() != sellerId) throw new ValidationException("That product belongs to another seller.");
        if (auctionDao.hasOpenAuction(productId)) throw new ValidationException("This product already has a running or scheduled auction.");

        AuctionStatus status = start.isAfter(LocalDateTime.now()) ? AuctionStatus.SCHEDULED : AuctionStatus.ACTIVE;
        int id = auctionDao.insert(productId, startingPrice, minIncrement, start, end, status);
        Auction auction = auctionDao.findById(id).orElseThrow(() -> new IllegalStateException("Auction vanished"));
        launch(auction);
        return auction;
    }

    /** Registers the live object (if already running) and schedules the start/close timers. */
    private void launch(Auction a) {
        int id = a.getId();
        if (a.getStatus() == AuctionStatus.ACTIVE) {
            manager.register(new LiveAuction(a));
        } else {
            scheduler.schedule(toMillis(a.getStartTime()), "start " + id, () -> activate(id));
        }
        scheduler.schedule(toMillis(a.getEndTime()), "close " + id, () -> closeAuction(id));
    }

    /** Called once when the program starts: rebuild timers for auctions that were running when it last stopped. */
    public void recover() {
        List<Auction> unfinished = new ArrayList<>(auctionDao.findByStatus(AuctionStatus.ACTIVE));
        unfinished.addAll(auctionDao.findByStatus(AuctionStatus.SCHEDULED));
        unfinished.forEach(this::launch);          // method reference
    }

    private long toMillis(LocalDateTime t) { return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }

    private void activate(int auctionId) {
        Optional<Auction> found = auctionDao.findById(auctionId);
        if (found.isEmpty() || found.get().getStatus() != AuctionStatus.SCHEDULED) return;
        auctionDao.updateStatus(auctionId, AuctionStatus.ACTIVE);
        manager.register(new LiveAuction(auctionDao.findById(auctionId).get()));
        notifications.publish(found.get().getSellerId(), "Your auction #" + auctionId + " ("
                + found.get().getProductName() + ") is now LIVE.");
    }

    // ------------------------------------------------------------------ closing / cancelling

    /**
     * Closes an auction atomically using database row-level locking (SELECT ... FOR UPDATE).
     * The MySQL database remains the authoritative single source of truth across all threads
     * and separate terminal processes.
     *
     * If the auction is already CLOSED or CANCELLED, this completes gracefully as an idempotent no-op
     * without throwing or logging spurious errors.
     * Genuine database errors are caught, logged with detail, and rethrown as DatabaseException.
     *
     * @return true if this invocation successfully performed the close; false if already closed.
     */
    public boolean closeAuction(int auctionId) {
        boolean closedByUs = false;

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                // 1. Lock the auction row in MySQL
                Optional<Auction> opt = auctionDao.findByIdForUpdate(con, auctionId);
                if (opt.isEmpty()) {
                    con.rollback();
                    return false;
                }

                Auction a = opt.get();

                // 2. Check if already closed or cancelled
                if (a.getStatus() == AuctionStatus.CLOSED || a.getStatus() == AuctionStatus.CANCELLED) {
                    con.commit();
                    manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
                    manager.remove(auctionId);
                    return false;
                }

                // 3. The auction is ACTIVE / SCHEDULED: mark CLOSED and record result
                auctionDao.updateStatus(con, auctionId, AuctionStatus.CLOSED);
                resultDao.insert(con, auctionId, a.getHighestBidderId(), a.getHighestBid(), LocalDateTime.now());

                con.commit();
                closedByUs = true;

            } catch (SQLException e) {
                try {
                    con.rollback();
                } catch (SQLException rollbackEx) {
                    // ignore rollback exception
                }

                // If duplicate entry on auction_results, another terminal committed right before us
                if (e.getErrorCode() == 1062 || (e.getMessage() != null && e.getMessage().contains("Duplicate entry"))) {
                    manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
                    manager.remove(auctionId);
                    return false;
                }

                // Genuine database failure: log meaningful context and rethrow
                System.err.println("[AuctionService] Genuine database failure while closing auction #"
                        + auctionId + ": " + e.getMessage());
                throw new DatabaseException("Could not close auction #" + auctionId + " due to database error", e);
            }
        } catch (SQLException e) {
            System.err.println("[AuctionService] Could not obtain database connection to close auction #"
                    + auctionId + ": " + e.getMessage());
            throw new DatabaseException("Could not connect to database to close auction #" + auctionId, e);
        }

        if (closedByUs) {
            manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
            manager.remove(auctionId);
            announceResult(auctionId);
            return true;
        }

        return false;
    }

    /**
     * Allows a seller to stop their active auction early.
     * Declares the current highest bidder as the winner at the current highest bid.
     * If no bids were placed, closes with no winner.
     * Atomic, database-authoritative via SELECT ... FOR UPDATE.
     *
     * @return true if stopped by this call, false if already closed/cancelled.
     */
    public boolean stopAuction(int auctionId, int sellerId) {
        boolean stoppedByUs = false;

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                Optional<Auction> opt = auctionDao.findByIdForUpdate(con, auctionId);
                if (opt.isEmpty()) {
                    con.rollback();
                    throw new ValidationException("No auction with id " + auctionId);
                }

                Auction a = opt.get();
                if (a.getSellerId() != sellerId) {
                    con.rollback();
                    throw new ValidationException("That is not your auction.");
                }

                if (a.getStatus() == AuctionStatus.CLOSED || a.getStatus() == AuctionStatus.CANCELLED) {
                    con.commit();
                    manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
                    manager.remove(auctionId);
                    return false;
                }

                if (a.getStatus() != AuctionStatus.ACTIVE) {
                    con.rollback();
                    throw new ValidationException("Only active auctions can be stopped (current status: " + a.getStatus() + ").");
                }

                // Close at the latest committed highest bid
                auctionDao.updateStatus(con, auctionId, AuctionStatus.CLOSED);
                resultDao.insert(con, auctionId, a.getHighestBidderId(), a.getHighestBid(), LocalDateTime.now());

                con.commit();
                stoppedByUs = true;

            } catch (SQLException e) {
                try {
                    con.rollback();
                } catch (SQLException rollbackEx) {
                    // ignore
                }

                if (e.getErrorCode() == 1062 || (e.getMessage() != null && e.getMessage().contains("Duplicate entry"))) {
                    manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
                    manager.remove(auctionId);
                    return false;
                }

                System.err.println("[AuctionService] Database failure while stopping auction #"
                        + auctionId + ": " + e.getMessage());
                throw new DatabaseException("Could not stop auction #" + auctionId + " due to database error", e);
            }
        } catch (SQLException e) {
            System.err.println("[AuctionService] Could not obtain database connection to stop auction #"
                    + auctionId + ": " + e.getMessage());
            throw new DatabaseException("Could not connect to database to stop auction #" + auctionId, e);
        }

        if (stoppedByUs) {
            manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
            manager.remove(auctionId);
            announceResult(auctionId);
            return true;
        }

        return false;
    }

    /**
     * Deletes an auction owned by the seller IF AND ONLY IF zero bids have been placed.
     * Enforced authoritatively inside a database transaction with SELECT ... FOR UPDATE.
     * If bids exist, refuses deletion with the required user-facing message.
     */
    public void deleteAuction(int auctionId, int sellerId) {
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                Optional<Auction> opt = auctionDao.findByIdForUpdate(con, auctionId);
                if (opt.isEmpty()) {
                    con.rollback();
                    throw new ValidationException("No auction with id " + auctionId);
                }

                Auction a = opt.get();
                if (a.getSellerId() != sellerId) {
                    con.rollback();
                    throw new ValidationException("That is not your auction.");
                }

                // Check bids in database
                int bidCount = bidDao.countByAuction(con, auctionId);
                if (bidCount > 0 || a.getHighestBidderId() != 0 || a.getHighestBid() > 0) {
                    con.rollback();
                    throw new ValidationException("This auction cannot be deleted because bidders have already participated. Only an administrator can cancel this auction.");
                }

                // Safe deletion: remove results (if any), then remove auction
                resultDao.deleteByAuction(con, auctionId);
                auctionDao.delete(con, auctionId);

                con.commit();
                manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
                manager.remove(auctionId);

            } catch (SQLException e) {
                try {
                    con.rollback();
                } catch (SQLException rollbackEx) {
                    // ignore
                }
                throw new DatabaseException("Could not delete auction #" + auctionId, e);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not connect to database to delete auction #" + auctionId, e);
        }
    }

    /**
     * Administrator-only cancellation. Cancels the auction even if bids have been placed.
     * Does NOT declare a winner or record a winning result.
     * Preserves the auction record and entire bid history for auditing.
     * Notifies seller and all distinct participating bidders.
     */
    public void cancelAuctionByAdmin(int auctionId, int adminId) {
        Auction auction;
        List<Integer> participatingBidderIds = new ArrayList<>();

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                Optional<Auction> opt = auctionDao.findByIdForUpdate(con, auctionId);
                if (opt.isEmpty()) {
                    con.rollback();
                    throw new ValidationException("No auction with id " + auctionId);
                }

                auction = opt.get();
                if (auction.getStatus() == AuctionStatus.CLOSED || auction.getStatus() == AuctionStatus.CANCELLED) {
                    con.rollback();
                    throw new ValidationException("This auction is already " + auction.getStatus() + ".");
                }

                // Update status to CANCELLED (no winner declared, no resultDao insert)
                auctionDao.updateStatus(con, auctionId, AuctionStatus.CANCELLED);

                // Collect distinct bidders from bids table (which remains intact)
                List<Bid> bids = bidDao.findByAuction(auctionId);
                for (Bid b : bids) {
                    if (!participatingBidderIds.contains(b.getBidderId())) {
                        participatingBidderIds.add(b.getBidderId());
                    }
                }

                con.commit();

            } catch (SQLException e) {
                try {
                    con.rollback();
                } catch (SQLException rollbackEx) {
                    // ignore
                }
                throw new DatabaseException("Could not cancel auction #" + auctionId, e);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not connect to database to cancel auction #" + auctionId, e);
        }

        // Synchronize in-memory monitor and notify watching threads
        manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
        manager.remove(auctionId);

        // Notify seller and all participating bidders
        notifications.publish(auction.getSellerId(), "Your auction #" + auction.getId() + " ("
                + auction.getProductName() + ") was cancelled by an administrator.");

        String bidderMsg = "Auction #" + auction.getId() + " ("
                + auction.getProductName() + ") was cancelled by an administrator.";
        for (int bidderId : participatingBidderIds) {
            notifications.publish(bidderId, bidderMsg);
        }
    }

    /** Legacy / generic cancel: admin cancels via cancelAuctionByAdmin, seller deletes via deleteAuction. */
    public void cancelAuction(int auctionId, int requesterId, boolean isAdmin) {
        if (isAdmin) {
            cancelAuctionByAdmin(auctionId, requesterId);
        } else {
            deleteAuction(auctionId, requesterId);
        }
    }

    private void announceResult(int auctionId) {
        Auction a = auctionDao.findById(auctionId).orElseThrow(() -> new IllegalStateException("Auction vanished"));
        AuctionResult r = resultDao.findByAuction(auctionId).orElseThrow(() -> new IllegalStateException("Result missing"));
        if (r.hasWinner()) {
            notifications.publish(r.getWinnerId(), "YOU WON auction #" + auctionId + " (" + a.getProductName()
                    + ") for " + Formatter.money(r.getWinningAmount()) + "!");
            notifications.publish(a.getSellerId(), "Your auction #" + auctionId + " (" + a.getProductName()
                    + ") SOLD to " + r.getWinnerName() + " for " + Formatter.money(r.getWinningAmount()) + ".");
        } else {
            notifications.publish(a.getSellerId(), "Your auction #" + auctionId + " (" + a.getProductName()
                    + ") ended with no bids.");
        }
        writeSummary(a, r);
    }

    /** Active auctions belonging to a specific seller, ending soonest first. */
    public List<Auction> listActiveBySeller(int sellerId) {
        List<Auction> list = auctionDao.findBySeller(sellerId);
        LocalDateTime now = LocalDateTime.now();
        list.removeIf(a -> a.getStatus() != AuctionStatus.ACTIVE || a.getEndTime().isBefore(now));
        Collections.sort(list);
        return list;
    }

    // ------------------------------------------------------------------ queries

    public Optional<Auction> find(int auctionId) { return auctionDao.findById(auctionId); }

    /** Running auctions, ending soonest first. */
    public List<Auction> listActive() {
        List<Auction> list = auctionDao.findByStatus(AuctionStatus.ACTIVE);
        LocalDateTime now = LocalDateTime.now();
        Iterator<Auction> it = list.iterator();
        while (it.hasNext()) {                     // Iterator.remove(): the safe way to delete while looping
            if (it.next().getEndTime().isBefore(now)) it.remove();
        }
        Collections.sort(list);                    // uses Auction.compareTo (Comparable)
        return list;
    }

    public List<Auction> listScheduled() { return auctionDao.findByStatus(AuctionStatus.SCHEDULED); }

    public List<Auction> listAll() { return auctionDao.findAll(); }

    public List<Auction> listBySeller(int sellerId) { return auctionDao.findBySeller(sellerId); }

    public List<Bid> bidsOf(int auctionId) { return bidDao.findByAuction(auctionId); }

    /**
     * Looks up the in-memory LiveAuction.
     * If not in manager yet (e.g. started by another terminal), automatically recovers
     * and registers it from MySQL if active.
     */
    public Optional<LiveAuction> findLive(int auctionId) {
        Optional<LiveAuction> liveOpt = manager.find(auctionId);
        if (liveOpt.isPresent()) return liveOpt;

        Optional<Auction> a = auctionDao.findById(auctionId);
        if (a.isPresent() && a.get().getStatus() == AuctionStatus.ACTIVE) {
            LiveAuction live = new LiveAuction(a.get());
            manager.register(live);
            return Optional.of(live);
        }
        return Optional.empty();
    }

    public AuctionManager getManager() { return manager; }

    public List<AuctionResult> resultsForSeller(int sellerId) { return resultDao.findBySeller(sellerId); }

    public List<AuctionResult> resultsWonBy(int bidderId) { return resultDao.findWonBy(bidderId); }

    // ------------------------------------------------------------------ summary file

    private void writeSummary(Auction a, AuctionResult r) {
        new File(SUMMARY_DIR).mkdirs();
        File file = new File(SUMMARY_DIR, "auction_" + a.getId() + ".txt");
        List<Bid> bids = bidDao.findByAuction(a.getId());
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            out.println("AUCTION SUMMARY #" + a.getId());
            out.println(Formatter.line('=', 40));
            out.println("Product       : " + a.getProductName() + " (" + a.getCategoryName() + ")");
            out.println("Seller        : " + a.getSellerName());
            out.println("Starting price: " + Formatter.money(a.getStartingPrice()));
            out.println("Ran from      : " + Formatter.time(a.getStartTime()) + " to " + Formatter.time(a.getEndTime()));
            out.println("Total bids    : " + bids.size());
            out.println(r.hasWinner()
                    ? "WINNER        : " + r.getWinnerName() + " at " + Formatter.money(r.getWinningAmount())
                    : "WINNER        : none (no bids)");
            out.println("\nBid history (highest first):");
            for (Bid b : bids) {
                out.println("  " + Formatter.time(b.getPlacedAt()) + "  " + b.getBidderName() + "  " + Formatter.money(b.getAmount()));
            }
        } catch (IOException e) {
            System.err.println("Could not write summary: " + e.getMessage());
        }
    }

    public String readSummary(int auctionId) {
        File file = new File(SUMMARY_DIR, "auction_" + auctionId + ".txt");
        if (!file.exists()) throw new ValidationException("No summary yet. It is created when an auction closes.");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) sb.append(line).append('\n');
        } catch (IOException e) {
            throw new ValidationException("Could not read summary: " + e.getMessage());
        }
        return sb.toString();
    }
    public boolean closeAuctionAgain(int auctionId) {
        boolean closedByUs = false;

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                // 1. Lock the auction row in MySQL
                Optional<Auction> opt = auctionDao.findByIdForUpdate(con, auctionId);
                if (opt.isEmpty()) {
                    con.rollback();
                    return false;
                }

                Auction a = opt.get();

                // 2. Check if already closed or cancelled
                if (a.getStatus() == AuctionStatus.CLOSED || a.getStatus() == AuctionStatus.CANCELLED) {
                    con.commit();
                    manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
                    manager.remove(auctionId);
                    return false;
                }

                // 3. The auction is ACTIVE / SCHEDULED: mark CLOSED and record result
                auctionDao.updateStatus(con, auctionId, AuctionStatus.CLOSED);
                resultDao.insert(con, auctionId, a.getHighestBidderId(), a.getHighestBid(), LocalDateTime.now());

                con.commit();
                closedByUs = true;

            } catch (SQLException e) {
                try {
                    con.rollback();
                } catch (SQLException rollbackEx) {
                    // ignore rollback exception
                }

                // If duplicate entry on auction_results, another terminal committed right before us
                if (e.getErrorCode() == 1062 || (e.getMessage() != null && e.getMessage().contains("Duplicate entry"))) {
                    manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
                    manager.remove(auctionId);
                    return false;
                }

                // Genuine database failure: log meaningful context and rethrow
                System.err.println("[AuctionService] Genuine database failure while closing auction #"
                        + auctionId + ": " + e.getMessage());
                throw new DatabaseException("Could not close auction #" + auctionId + " due to database error", e);
            }
        } catch (SQLException e) {
            System.err.println("[AuctionService] Could not obtain database connection to close auction #"
                    + auctionId + ": " + e.getMessage());
            throw new DatabaseException("Could not connect to database to close auction #" + auctionId, e);
        }

        if (closedByUs) {
            manager.find(auctionId).ifPresent(LiveAuction::updateClosed);
            manager.remove(auctionId);
            announceResult(auctionId);
            return true;
        }

        return false;
    }
}
