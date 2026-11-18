package com.bidsphere.service;

import com.bidsphere.concurrency.LiveAuction;
import com.bidsphere.dao.AuctionDao;
import com.bidsphere.dao.BidDao;
import com.bidsphere.dao.UserDao;
import com.bidsphere.exception.BidRejectedException;
import com.bidsphere.model.Auction;
import com.bidsphere.model.Bid;
import com.bidsphere.model.User;
import com.bidsphere.util.Formatter;
import com.bidsphere.util.TransactionRunner;
import com.bidsphere.util.Validator;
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
     * Many threads may call this at the same time. The real protection is inside LiveAuction.placeBid
     * (synchronized). Here we only prepare, delegate, and send notifications AFTER the lock is released.
     */
    public void placeBid(int bidderId, int auctionId, long amount) throws BidRejectedException {
        Validator.positiveAmount(amount, "Bid amount");
        User bidder = userDao.findById(bidderId).orElseThrow(() -> new BidRejectedException("Unknown user."));
        if (!bidder.isActive()) throw new BidRejectedException("Your account is deactivated.");

        LiveAuction live = auctionService.findLive(auctionId)
                .orElseThrow(() -> new BidRejectedException("Auction #" + auctionId + " is not running."));

        int outbidUser = live.placeBid(bidderId, amount, () -> saveBid(auctionId, bidderId, amount));

        Optional<Auction> a = auctionDao.findById(auctionId);
        String product = a.map(Auction::getProductName).orElse("auction #" + auctionId);
        notifications.publish(outbidUser, "You were OUTBID on #" + auctionId + " (" + product + "). New highest: "
                + Formatter.money(amount) + " by " + bidder.getUsername() + ".");
        a.ifPresent(x -> notifications.publish(x.getSellerId(), "New bid on #" + auctionId + " (" + product + "): "
                + Formatter.money(amount) + " by " + bidder.getUsername() + "."));
    }

    /** One TRANSACTION: insert the bid row AND update the auction's highest bid, or neither. */
    private void saveBid(int auctionId, int bidderId, long amount) throws SQLException {
        TransactionRunner.run(con -> {
            bidDao.insert(con, auctionId, bidderId, amount, LocalDateTime.now());
            if (!auctionDao.updateHighestBid(con, auctionId, amount, bidderId)) {
                throw new SQLException("Auction state changed; bid not saved.");
            }
        });
    }

    /** 0 means the auction is not running. */
    public long getMinimumNextBid(int auctionId) {
        return auctionService.findLive(auctionId).filter(LiveAuction::isOpen).map(LiveAuction::getMinimumNextBid).orElse(0L);
    }

    public List<Bid> historyOf(int bidderId) { return bidDao.findByBidder(bidderId); }
}
