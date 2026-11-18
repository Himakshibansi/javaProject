package com.bidsphere.service;

import com.bidsphere.concurrency.AuctionManager;
import com.bidsphere.concurrency.AuctionScheduler;
import com.bidsphere.concurrency.LiveAuction;
import com.bidsphere.dao.AuctionDao;
import com.bidsphere.dao.BidDao;
import com.bidsphere.dao.ProductDao;
import com.bidsphere.dao.ResultDao;
import com.bidsphere.exception.DatabaseException;
import com.bidsphere.exception.ValidationException;
import com.bidsphere.model.Auction;
import com.bidsphere.model.AuctionResult;
import com.bidsphere.model.AuctionStatus;
import com.bidsphere.model.Bid;
import com.bidsphere.model.Product;
import com.bidsphere.util.Formatter;
import com.bidsphere.util.TransactionRunner;
import com.bidsphere.util.Validator;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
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

    /** Closes an auction exactly once: status + result are saved in ONE transaction. Safe to call twice. */
    public void closeAuction(int auctionId) {
        Optional<LiveAuction> found = manager.find(auctionId);
        if (found.isEmpty()) return;               // already closed, cancelled or never started
        LiveAuction live = found.get();
        boolean closedNow = live.close(() -> TransactionRunner.run(con -> {
            auctionDao.updateStatus(con, auctionId, AuctionStatus.CLOSED);
            resultDao.insert(con, auctionId, live.getHighestBidderId(), live.getHighestBid(), LocalDateTime.now());
        }));
        if (!closedNow) return;
        manager.remove(auctionId);
        announceResult(auctionId);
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

    /** Seller may cancel only before any bid; an admin may cancel anything that is not finished. */
    public void cancelAuction(int auctionId, int requesterId, boolean isAdmin) {
        Auction a = auctionDao.findById(auctionId).orElseThrow(() -> new ValidationException("No auction with id " + auctionId));
        if (!isAdmin && a.getSellerId() != requesterId) throw new ValidationException("That is not your auction.");
        if (a.getStatus() == AuctionStatus.CLOSED || a.getStatus() == AuctionStatus.CANCELLED) {
            throw new ValidationException("This auction is already " + a.getStatus() + ".");
        }
        Optional<LiveAuction> live = manager.find(auctionId);
        if (live.isPresent()) {
            if (!isAdmin && live.get().getHighestBidderId() != 0) {
                throw new ValidationException("Bids have been placed, so only an admin can cancel it now.");
            }
            int bidderToTell = live.get().getHighestBidderId();
            live.get().close(() -> auctionDao.updateStatus(auctionId, AuctionStatus.CANCELLED));
            manager.remove(auctionId);
            notifications.publish(bidderToTell, "Auction #" + auctionId + " (" + a.getProductName() + ") was cancelled.");
        } else {
            auctionDao.updateStatus(auctionId, AuctionStatus.CANCELLED);
        }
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

    public Optional<LiveAuction> findLive(int auctionId) { return manager.find(auctionId); }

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
}
