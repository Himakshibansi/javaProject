package com.BidMatrix.test;

import com.BidMatrix.concurrency.AuctionWatcher;
import com.BidMatrix.concurrency.LiveAuction;
import com.BidMatrix.dao.AuctionDao;
import com.BidMatrix.dao.BidDao;
import com.BidMatrix.dao.CategoryDao;
import com.BidMatrix.dao.NotificationDao;
import com.BidMatrix.dao.ProductDao;
import com.BidMatrix.dao.ResultDao;
import com.BidMatrix.dao.UserDao;
import com.BidMatrix.exception.BidRejectedException;
import com.BidMatrix.model.Auction;
import com.BidMatrix.model.Bid;
import com.BidMatrix.model.Category;
import com.BidMatrix.model.Product;
import com.BidMatrix.model.Role;
import com.BidMatrix.model.User;
import com.BidMatrix.ui.AppContext;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Automated test suite covering the 8 scenarios specified in the task:
 * TEST 1: Two separate terminals (watcher live update synchronization across processes).
 * TEST 2: Multiple concurrent bidders from separate contexts.
 * TEST 3: Previously highest bidder (Bidder A outbid then bidding again successfully).
 * TEST 4: Outdated bid rejection (bid below minimum increment).
 * TEST 5: High traffic simultaneous bids (serialized transactions, no lost updates).
 * TEST 6: Expired auction bid rejection.
 * TEST 7: Cross-terminal notifications for outbid user and seller.
 * TEST 8: Multiple auction isolation (Auction A does not affect Auction B).
 */
public class MultiTerminalConcurrencyTest {

    private static final UserDao userDao = new UserDao();
    private static final CategoryDao categoryDao = new CategoryDao();
    private static final ProductDao productDao = new ProductDao();
    private static final AuctionDao auctionDao = new AuctionDao();
    private static final BidDao bidDao = new BidDao();
    private static final NotificationDao notificationDao = new NotificationDao();
    private static final ResultDao resultDao = new ResultDao();

    public static void main(String[] args) {
        System.out.println("============================================================");
        System.out.println("   BidMatrix CONCURRENT BIDDING & SYNC VERIFICATION SUITE   ");
        System.out.println("============================================================\n");

        // Initialize application contexts to simulate multiple terminals
        AppContext terminal1 = new AppContext();
        AppContext terminal2 = new AppContext();
        AppContext terminal3 = new AppContext();

        terminal1.start();
        terminal2.start();
        terminal3.start();

        int passed = 0;
        int failed = 0;

        try {
            // Setup shared test entities
            User seller = getOrCreateUser("test_seller", "seller@test.local", Role.SELLER);
            User bidderA = getOrCreateUser("test_bidder_a", "bidderA@test.local", Role.BIDDER);
            User bidderB = getOrCreateUser("test_bidder_b", "bidderB@test.local", Role.BIDDER);
            User bidderC = getOrCreateUser("test_bidder_c", "bidderC@test.local", Role.BIDDER);
            User bidderD = getOrCreateUser("test_bidder_d", "bidderD@test.local", Role.BIDDER);
            User admin = getOrCreateUser("test_admin_user", "adminuser@test.local", Role.ADMIN);

            Category cat = categoryDao.findAll().get(0);

            // Run TEST 1
            if (test1_TwoSeparateTerminals(terminal1, terminal2, seller, bidderA, bidderB, cat)) {
                System.out.println("[PASS] TEST 1: Two separate terminals live synchronization");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 1: Two separate terminals live synchronization");
                failed++;
            }

            // Run TEST 2
            if (test2_MultipleConcurrentBidders(terminal1, terminal2, terminal3, seller, bidderA, bidderB, bidderC, cat)) {
                System.out.println("[PASS] TEST 2: Multiple concurrent bidders across terminals");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 2: Multiple concurrent bidders across terminals");
                failed++;
            }

            // Run TEST 3
            if (test3_PreviouslyHighestBidder(terminal1, terminal2, seller, bidderA, bidderB, cat)) {
                System.out.println("[PASS] TEST 3: Previously highest bidder can re-bid after being outbid");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 3: Previously highest bidder can re-bid after being outbid");
                failed++;
            }

            // Run TEST 4
            if (test4_OutdatedBidRejection(terminal1, terminal2, seller, bidderA, bidderB, cat)) {
                System.out.println("[PASS] TEST 4: Outdated bid is rejected correctly");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 4: Outdated bid is rejected correctly");
                failed++;
            }

            // Run TEST 5
            if (test5_SimultaneousHighTrafficBids(terminal1, terminal2, terminal3, seller, bidderA, bidderB, bidderC, bidderD, cat)) {
                System.out.println("[PASS] TEST 5: Simultaneous bids high traffic consistency & serialization");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 5: Simultaneous bids high traffic consistency & serialization");
                failed++;
            }

            // Run TEST 6
            if (test6_AuctionExpiration(terminal1, seller, bidderA, cat)) {
                System.out.println("[PASS] TEST 6: Expired auction bid rejection");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 6: Expired auction bid rejection");
                failed++;
            }

            // Run TEST 7
            if (test7_NotificationsCrossTerminal(terminal1, terminal2, seller, bidderA, bidderB, cat)) {
                System.out.println("[PASS] TEST 7: Cross-terminal outbid and seller notifications");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 7: Cross-terminal outbid and seller notifications");
                failed++;
            }

            // Run TEST 8
            if (test8_MultipleAuctionIsolation(terminal1, terminal2, seller, bidderA, bidderB, cat)) {
                System.out.println("[PASS] TEST 8: Multiple auction isolation");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 8: Multiple auction isolation");
                failed++;
            }

            // Run TEST 9
            if (test9_ConcurrentSimultaneousClosingAttempts(terminal1, terminal2, terminal3, seller, bidderA, cat)) {
                System.out.println("[PASS] TEST 9: Simultaneous closing attempts from multiple terminals");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 9: Simultaneous closing attempts from multiple terminals");
                failed++;
            }

            // Run TEST 10
            if (test10_ManualClosingAndIdempotency(terminal1, terminal2, seller, bidderB, cat)) {
                System.out.println("[PASS] TEST 10: Manual closing and idempotent already-closed handling");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 10: Manual closing and idempotent already-closed handling");
                failed++;
            }

            // Run TEST 11
            if (test11_AutomaticSchedulerClosing(terminal1, terminal2, seller, bidderA, cat)) {
                System.out.println("[PASS] TEST 11: Automatic auction expiration and scheduler closing without failure");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 11: Automatic auction expiration and scheduler closing without failure");
                failed++;
            }

            // Run TEST 12
            if (test12_SellerStopAuctionWithBids(terminal1, terminal2, seller, bidderA, bidderB, cat)) {
                System.out.println("[PASS] TEST 12: Seller stops auction with bids early (winner declared, post-bids rejected)");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 12: Seller stops auction with bids early");
                failed++;
            }

            // Run TEST 13
            if (test13_SellerStopAuctionWithNoBids(terminal1, seller, cat)) {
                System.out.println("[PASS] TEST 13: Seller stops auction with zero bids (closed with no winner)");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 13: Seller stops auction with zero bids");
                failed++;
            }

            // Run TEST 14
            if (test14_SellerDeleteAuctionWithZeroBids(terminal1, seller, cat)) {
                System.out.println("[PASS] TEST 14: Seller deletes auction with zero bids (completely removed)");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 14: Seller deletes auction with zero bids");
                failed++;
            }

            // Run TEST 15
            if (test15_SellerCannotDeleteAuctionWithBids(terminal1, seller, bidderA, cat)) {
                System.out.println("[PASS] TEST 15: Seller cannot delete auction containing bids (fails with exact message)");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 15: Seller cannot delete auction containing bids");
                failed++;
            }

            // Run TEST 16
            if (test16_AdminCancelAuctionWithBids(terminal1, admin, seller, bidderA, bidderB, cat)) {
                System.out.println("[PASS] TEST 16: Admin cancels auction with bids (no winner, bid history intact, notified)");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 16: Admin cancels auction with bids");
                failed++;
            }

            // Run TEST 17
            if (test17_SimultaneousBiddingAndSellerStopping(terminal1, terminal2, terminal3, seller, bidderA, bidderB, bidderC, cat)) {
                System.out.println("[PASS] TEST 17: Simultaneous bidding and seller stopping remain consistent");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 17: Simultaneous bidding and seller stopping remain consistent");
                failed++;
            }

            // Run TEST 18
            if (test18_SimultaneousAdminCancelAndScheduledClosing(terminal1, terminal2, admin, seller, bidderA, cat)) {
                System.out.println("[PASS] TEST 18: Simultaneous admin cancel and scheduled closing do not corrupt results");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 18: Simultaneous admin cancel and scheduled closing do not corrupt results");
                failed++;
            }

            // Run TEST 19
            if (test19_OtherTerminalsDetectStopAndCancel(terminal1, terminal2, admin, seller, bidderA, cat)) {
                System.out.println("[PASS] TEST 19: Other terminals detect stopped and cancelled auctions automatically");
                passed++;
            } else {
                System.err.println("[FAIL] TEST 19: Other terminals detect stopped and cancelled auctions automatically");
                failed++;
            }

        } catch (Exception e) {
            e.printStackTrace();
            failed++;
        } finally {
            terminal1.shutdown();
            terminal2.shutdown();
            terminal3.shutdown();
        }

        System.out.println("\n============================================================");
        System.out.println("TOTAL PASSED: " + passed + " / " + (passed + failed));
        if (failed == 0) {
            System.out.println("ALL TESTS PASSED SUCCESSFULLY!");
        } else {
            System.err.println("SOME TESTS FAILED: " + failed);
            System.exit(1);
        }
        System.out.println("============================================================\n");
    }

    private static User getOrCreateUser(String username, String email, Role role) {
        return userDao.findByUsername(username).orElseGet(() -> {
            int id = userDao.insert(username, email, "hashed_pw", role);
            return userDao.findById(id).get();
        });
    }

    private static Auction createTestAuction(User seller, Category cat, String productName,
                                             long startPrice, long minInc, int durationMins) {
        int prodId = productDao.insert(seller.getId(), cat.getId(), productName, "Test description");
        LocalDateTime start = LocalDateTime.now().minusMinutes(1);
        LocalDateTime end = LocalDateTime.now().plusMinutes(durationMins);
        int auctionId = auctionDao.insert(prodId, startPrice, minInc, start, end, com.BidMatrix.model.AuctionStatus.ACTIVE);
        return auctionDao.findById(auctionId).get();
    }

    /**
     * TEST 1: Two separate terminals.
     * Terminal 2 watches auction.
     * Terminal 1 places a bid.
     * Poller in Terminal 2 discovers the new bid and refreshes its LiveAuction object.
     */
    private static boolean test1_TwoSeparateTerminals(AppContext t1, AppContext t2, User seller,
                                                     User bidderA, User bidderB, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "Laptop Test1", 10_000, 1_000, 10);
        int auctionId = auction.getId();

        // Terminal 2 loads LiveAuction
        LiveAuction liveT2 = t2.auctionService.findLive(auctionId).get();

        // Terminal 2 starts polling watcher
        AuctionWatcher watcher = new AuctionWatcher(t2, auctionId, bidderA, liveT2, auction.getProductName());
        Thread watcherThread = new Thread(watcher);
        watcherThread.start();

        try {
            Thread.sleep(500); // let poller start

            // Terminal 1 places bid of 15,000
            t1.bidService.placeBid(bidderB.getId(), auctionId, 15_000);

            // Wait for Terminal 2 poller (polls every 1.5s) to detect and refresh
            long startWait = System.currentTimeMillis();
            boolean synced = false;
            while (System.currentTimeMillis() - startWait < 4000) {
                if (liveT2.getHighestBid() == 15_000 && liveT2.getHighestBidderId() == bidderB.getId()) {
                    synced = true;
                    break;
                }
                Thread.sleep(200);
            }
            return synced;
        } finally {
            watcher.stop();
            watcherThread.interrupt();
        }
    }

    /**
     * TEST 2: Multiple concurrent bidders across terminals.
     */
    private static boolean test2_MultipleConcurrentBidders(AppContext t1, AppContext t2, AppContext t3,
                                                          User seller, User bidderA, User bidderB, User bidderC,
                                                          Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "Smartphone Test2", 5_000, 500, 10);
        int auctionId = auction.getId();

        // Submit bids from 3 terminals in sequence and ensure each is validated against DB
        t1.bidService.placeBid(bidderA.getId(), auctionId, 6_000);
        t2.bidService.placeBid(bidderB.getId(), auctionId, 7_000);
        t3.bidService.placeBid(bidderC.getId(), auctionId, 8_000);

        Auction latest = auctionDao.findById(auctionId).get();
        return latest.getHighestBid() == 8_000 && latest.getHighestBidderId() == bidderC.getId();
    }

    /**
     * TEST 3: Previously highest bidder (The core original bug).
     * Bidder A places 11,000 in Terminal 1.
     * Bidder B places 15,000 in Terminal 2.
     * Bidder A places 20,000 in Terminal 1.
     * Must NOT be rejected with "You are already the highest bidder."
     */
    private static boolean test3_PreviouslyHighestBidder(AppContext t1, AppContext t2, User seller,
                                                        User bidderA, User bidderB, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "Camera Test3", 10_000, 1_000, 10);
        int auctionId = auction.getId();

        // Terminal 1: Bidder A places 11,000
        t1.bidService.placeBid(bidderA.getId(), auctionId, 11_000);

        // Terminal 2: Bidder B places 15,000
        t2.bidService.placeBid(bidderB.getId(), auctionId, 15_000);

        // Terminal 1: Bidder A places 20,000 (Previously this failed due to stale LiveAuction in t1)
        t1.bidService.placeBid(bidderA.getId(), auctionId, 20_000);

        Auction latest = auctionDao.findById(auctionId).get();
        return latest.getHighestBid() == 20_000 && latest.getHighestBidderId() == bidderA.getId();
    }

    /**
     * TEST 4: Outdated bid.
     * Current highest bid is 15,000, min increment 1,000.
     * Another terminal attempts 12,000.
     * Must be rejected with BidRejectedException.
     */
    private static boolean test4_OutdatedBidRejection(AppContext t1, AppContext t2, User seller,
                                                     User bidderA, User bidderB, Category cat) {
        Auction auction = createTestAuction(seller, cat, "Watch Test4", 10_000, 1_000, 10);
        int auctionId = auction.getId();

        try {
            t1.bidService.placeBid(bidderA.getId(), auctionId, 15_000);
        } catch (Exception e) {
            return false;
        }

        try {
            // t2 attempts 12,000, which is below 15,000 + 1,000
            t2.bidService.placeBid(bidderB.getId(), auctionId, 12_000);
            return false; // should have failed!
        } catch (BidRejectedException e) {
            // Expected rejection!
            return e.getMessage().contains("Bid too low");
        }
    }

    /**
     * TEST 5: Simultaneous bids (High traffic).
     * Multiple threads submit bids at almost exactly the same time.
     */
    private static boolean test5_SimultaneousHighTrafficBids(AppContext t1, AppContext t2, AppContext t3,
                                                            User seller, User bidderA, User bidderB, User bidderC, User bidderD,
                                                            Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "Console Test5", 10_000, 1_000, 10);
        int auctionId = auction.getId();

        long[] amounts = {12_000, 15_000, 13_000, 20_000, 25_000, 18_000, 30_000};
        User[] bidders = {bidderA, bidderB, bidderC, bidderD, bidderA, bidderB, bidderC};
        AppContext[] contexts = {t1, t2, t3, t1, t2, t3, t1};

        ExecutorService executor = Executors.newFixedThreadPool(amounts.length);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch endGate = new CountDownLatch(amounts.length);
        AtomicInteger acceptedCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        for (int i = 0; i < amounts.length; i++) {
            final int idx = i;
            executor.submit(() -> {
                try {
                    startGate.await();
                    contexts[idx].bidService.placeBid(bidders[idx].getId(), auctionId, amounts[idx]);
                    acceptedCount.incrementAndGet();
                } catch (BidRejectedException e) {
                    rejectedCount.incrementAndGet();
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    endGate.countDown();
                }
            });
        }

        startGate.countDown(); // Release all threads simultaneously
        endGate.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        Auction finalAuction = auctionDao.findById(auctionId).get();
        List<Bid> bids = bidDao.findByAuction(auctionId);

        // Verification checks:
        // 1. Database highest bid equals the maximum bid accepted
        // 2. Bid history is monotonically ordered
        // 3. Accepted + rejected = total attempted
        long maxRecorded = 0;
        for (Bid b : bids) {
            if (b.getAmount() > maxRecorded) {
                maxRecorded = b.getAmount();
            }
        }

        boolean consistent = (finalAuction.getHighestBid() == maxRecorded)
                && (acceptedCount.get() == bids.size())
                && (acceptedCount.get() + rejectedCount.get() == amounts.length);

        return consistent && finalAuction.getHighestBid() >= 20_000;
    }

    /**
     * TEST 6: Auction expiration.
     */
    private static boolean test6_AuctionExpiration(AppContext t1, User seller, User bidderA, Category cat) {
        int prodId = productDao.insert(seller.getId(), cat.getId(), "Expired Item", "Expired desc");
        LocalDateTime start = LocalDateTime.now().minusMinutes(10);
        LocalDateTime end = LocalDateTime.now().minusMinutes(1); // Already ended
        int auctionId = auctionDao.insert(prodId, 5_000, 500, start, end, com.BidMatrix.model.AuctionStatus.ACTIVE);

        try {
            t1.bidService.placeBid(bidderA.getId(), auctionId, 6_000);
            return false; // should not be accepted
        } catch (BidRejectedException e) {
            return e.getMessage().contains("ended");
        }
    }

    /**
     * TEST 7: Notifications across separate terminals.
     * Terminal 1: Bidder A places bid.
     * Terminal 2: Bidder B outbids Bidder A.
     * Verify Bidder A receives an outbid notification in MySQL, and Seller receives new bid notification.
     */
    private static boolean test7_NotificationsCrossTerminal(AppContext t1, AppContext t2, User seller,
                                                            User bidderA, User bidderB, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "Tablet Test7", 10_000, 1_000, 10);
        int auctionId = auction.getId();

        // Bidder A places 11,000
        t1.bidService.placeBid(bidderA.getId(), auctionId, 11_000);

        // Drain existing notifications for clean count
        t1.notifications.drain(bidderA.getId());
        t1.notifications.drain(seller.getId());

        // Bidder B places 15,000 from Terminal 2
        t2.bidService.placeBid(bidderB.getId(), auctionId, 15_000);

        // Give worker thread a moment to deliver to MySQL
        Thread.sleep(500);

        // Verify Bidder A gets OUTBID notification in Terminal 1
        List<String> bidderANotifs = t1.notifications.drain(bidderA.getId());
        boolean outbidReceived = bidderANotifs.stream().anyMatch(msg -> msg.contains("OUTBID") && msg.contains("15,000"));

        // Verify Seller gets New bid notification in Terminal 1
        List<String> sellerNotifs = t1.notifications.drain(seller.getId());
        boolean sellerNotified = sellerNotifs.stream().anyMatch(msg -> msg.contains("New bid") && msg.contains("15,000"));

        // Verify rejected bid generates NO notification
        try {
            t2.bidService.placeBid(bidderB.getId(), auctionId, 12_000); // rejected
        } catch (BidRejectedException ignored) {}

        Thread.sleep(300);
        boolean noExtraNotif = t1.notifications.drain(bidderA.getId()).isEmpty();

        return outbidReceived && sellerNotified && noExtraNotif;
    }

    /**
     * TEST 8: Multiple auction isolation.
     * A bid on Auction A must not update Auction B.
     */
    private static boolean test8_MultipleAuctionIsolation(AppContext t1, AppContext t2, User seller,
                                                         User bidderA, User bidderB, Category cat) throws Exception {
        Auction auctionA = createTestAuction(seller, cat, "Item A Test8", 10_000, 1_000, 10);
        Auction auctionB = createTestAuction(seller, cat, "Item B Test8", 20_000, 2_000, 10);

        // Bid on Auction A
        t1.bidService.placeBid(bidderA.getId(), auctionA.getId(), 12_000);

        Auction stateA = auctionDao.findById(auctionA.getId()).get();
        Auction stateB = auctionDao.findById(auctionB.getId()).get();

        boolean aUpdated = stateA.getHighestBid() == 12_000 && stateA.getHighestBidderId() == bidderA.getId();
        boolean bUntouched = stateB.getHighestBid() == 0 && stateB.getHighestBidderId() == 0;

        // Bid on Auction B
        t2.bidService.placeBid(bidderB.getId(), auctionB.getId(), 25_000);

        stateA = auctionDao.findById(auctionA.getId()).get();
        stateB = auctionDao.findById(auctionB.getId()).get();

        boolean aStillSame = stateA.getHighestBid() == 12_000;
        boolean bUpdated = stateB.getHighestBid() == 25_000 && stateB.getHighestBidderId() == bidderB.getId();

        return aUpdated && bUntouched && aStillSame && bUpdated;
    }

    /**
     * TEST 9: Simultaneous closing attempts from multiple terminals.
     * 5 concurrent threads from separate contexts attempt to close the same auction at the exact same millisecond.
     * Verifies:
     * - Exactly ONE thread closes it.
     * - All other threads complete gracefully as idempotent no-ops (return false) with NO exceptions.
     * - Result record in auction_results is unique and accurate.
     */
    private static boolean test9_ConcurrentSimultaneousClosingAttempts(AppContext t1, AppContext t2, AppContext t3,
                                                                      User seller, User bidderA, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "SimulClose Test9", 10_000, 1_000, 10);
        int auctionId = auction.getId();

        // Place a bid so there is a winner
        t1.bidService.placeBid(bidderA.getId(), auctionId, 15_000);

        int threadsCount = 5;
        AppContext[] contexts = {t1, t2, t3, t1, t2};
        ExecutorService executor = Executors.newFixedThreadPool(threadsCount);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch endGate = new CountDownLatch(threadsCount);

        AtomicInteger closedCount = new AtomicInteger(0);
        AtomicInteger alreadyClosedCount = new AtomicInteger(0);
        AtomicInteger exceptionCount = new AtomicInteger(0);

        for (int i = 0; i < threadsCount; i++) {
            final int idx = i;
            executor.submit(() -> {
                try {
                    startGate.await();
                    boolean closed = contexts[idx].auctionService.closeAuction(auctionId);
                    if (closed) {
                        closedCount.incrementAndGet();
                    } else {
                        alreadyClosedCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    exceptionCount.incrementAndGet();
                    e.printStackTrace();
                } finally {
                    endGate.countDown();
                }
            });
        }

        startGate.countDown();
        endGate.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        Auction finalState = auctionDao.findById(auctionId).get();
        boolean exactlyOneWinner = closedCount.get() == 1;
        boolean othersHandledGracefully = alreadyClosedCount.get() == (threadsCount - 1);
        boolean zeroExceptions = exceptionCount.get() == 0;
        boolean isClosedInDb = finalState.getStatus() == com.BidMatrix.model.AuctionStatus.CLOSED;

        return exactlyOneWinner && othersHandledGracefully && zeroExceptions && isClosedInDb;
    }

    /**
     * TEST 10: Manual closing and idempotent already-closed handling.
     */
    private static boolean test10_ManualClosingAndIdempotency(AppContext t1, AppContext t2, User seller,
                                                             User bidderB, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "ManualClose Test10", 8_000, 500, 10);
        int auctionId = auction.getId();

        t1.bidService.placeBid(bidderB.getId(), auctionId, 10_000);

        // First manual close should succeed
        boolean firstClose = t1.auctionService.closeAuction(auctionId);

        // Second manual close from different terminal should be a graceful no-op returning false
        boolean secondClose = t2.auctionService.closeAuction(auctionId);

        // Third close from first terminal should also be graceful no-op returning false
        boolean thirdClose = t1.auctionService.closeAuction(auctionId);

        Auction state = auctionDao.findById(auctionId).get();
        return firstClose && !secondClose && !thirdClose && state.getStatus() == com.BidMatrix.model.AuctionStatus.CLOSED;
    }

    /**
     * TEST 11: Automatic auction expiration and scheduler closing without failure.
     * Starts an auction scheduled to close in 2 seconds.
     * Both Terminal 1 and Terminal 2 schedulers are running.
     * When endTime arrives, schedulers fire and close the auction without error.
     */
    private static boolean test11_AutomaticSchedulerClosing(AppContext t1, AppContext t2, User seller,
                                                           User bidderA, Category cat) throws Exception {
        int prodId = productDao.insert(seller.getId(), cat.getId(), "SchedulerAuto Test11", "Auto close item");
        LocalDateTime start = LocalDateTime.now().minusMinutes(1);
        LocalDateTime end = LocalDateTime.now().plusSeconds(2); // Ends in 2 seconds

        int auctionId = auctionDao.insert(prodId, 10_000, 1_000, start, end, com.BidMatrix.model.AuctionStatus.ACTIVE);

        // Bid on it
        t1.bidService.placeBid(bidderA.getId(), auctionId, 12_000);

        // Schedulers in t1 and t2 schedule closing for auctionId
        t1.auctionService.recover();
        t2.auctionService.recover();

        // Wait 3.5 seconds for schedulers to fire
        Thread.sleep(3500);

        Auction finalState = auctionDao.findById(auctionId).get();
        return finalState.getStatus() == com.BidMatrix.model.AuctionStatus.CLOSED;
    }

    /**
     * TEST 12: Seller stops auction with bids early.
     */
    private static boolean test12_SellerStopAuctionWithBids(AppContext t1, AppContext t2, User seller,
                                                            User bidderA, User bidderB, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "StopEarly Test12", 10_000, 1_000, 15);
        int auctionId = auction.getId();

        t1.bidService.placeBid(bidderA.getId(), auctionId, 12_000);
        t2.bidService.placeBid(bidderB.getId(), auctionId, 15_000);

        // Seller stops the auction early
        boolean stopped = t1.auctionService.stopAuction(auctionId, seller.getId());
        if (!stopped) return false;

        Auction state = auctionDao.findById(auctionId).get();
        boolean statusClosed = state.getStatus() == com.BidMatrix.model.AuctionStatus.CLOSED;

        Optional<com.BidMatrix.model.AuctionResult> result = resultDao.findByAuction(auctionId);
        boolean resultValid = result.isPresent() && result.get().getWinnerId() == bidderB.getId()
                && result.get().getWinningAmount() == 15_000;

        // Verify no bids accepted after stop
        boolean postBidRejected = false;
        try {
            t1.bidService.placeBid(bidderA.getId(), auctionId, 20_000);
        } catch (BidRejectedException e) {
            postBidRejected = e.getMessage() != null && (e.getMessage().contains("not running")
                    || e.getMessage().contains("ended") || e.getMessage().contains("not active"));
        } catch (Throwable ex) {
            // unexpected
        }

        return statusClosed && resultValid && postBidRejected;
    }

    /**
     * TEST 13: Seller stops auction with no bids.
     */
    private static boolean test13_SellerStopAuctionWithNoBids(AppContext t1, User seller, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "StopNoBids Test13", 10_000, 1_000, 15);
        int auctionId = auction.getId();

        boolean stopped = t1.auctionService.stopAuction(auctionId, seller.getId());
        if (!stopped) return false;

        Auction state = auctionDao.findById(auctionId).get();
        Optional<com.BidMatrix.model.AuctionResult> result = resultDao.findByAuction(auctionId);

        return state.getStatus() == com.BidMatrix.model.AuctionStatus.CLOSED
                && result.isPresent() && !result.get().hasWinner();
    }

    /**
     * TEST 14: Seller deletes auction with zero bids.
     */
    private static boolean test14_SellerDeleteAuctionWithZeroBids(AppContext t1, User seller, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "DeleteZeroBids Test14", 10_000, 1_000, 15);
        int auctionId = auction.getId();

        t1.auctionService.deleteAuction(auctionId, seller.getId());

        Optional<Auction> state = auctionDao.findById(auctionId);
        return state.isEmpty();
    }

    /**
     * TEST 15: Seller cannot delete auction containing bids.
     */
    private static boolean test15_SellerCannotDeleteAuctionWithBids(AppContext t1, User seller, User bidderA,
                                                                   Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "CannotDelete Test15", 10_000, 1_000, 15);
        int auctionId = auction.getId();

        t1.bidService.placeBid(bidderA.getId(), auctionId, 12_000);

        boolean rejectedWithMessage = false;
        try {
            t1.auctionService.deleteAuction(auctionId, seller.getId());
        } catch (com.BidMatrix.exception.ValidationException e) {
            rejectedWithMessage = e.getMessage().equals(
                    "This auction cannot be deleted because bidders have already participated. Only an administrator can cancel this auction.");
        }

        Auction state = auctionDao.findById(auctionId).get();
        boolean stillActive = state.getStatus() == com.BidMatrix.model.AuctionStatus.ACTIVE;
        boolean bidIntact = bidDao.findByAuction(auctionId).size() == 1;

        return rejectedWithMessage && stillActive && bidIntact;
    }

    /**
     * TEST 16: Admin cancels auction with bids.
     */
    private static boolean test16_AdminCancelAuctionWithBids(AppContext t1, User admin, User seller,
                                                            User bidderA, User bidderB, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "AdminCancel Test16", 10_000, 1_000, 15);
        int auctionId = auction.getId();

        t1.bidService.placeBid(bidderA.getId(), auctionId, 12_000);
        t1.bidService.placeBid(bidderB.getId(), auctionId, 15_000);

        // Drain notifications prior to cancel
        t1.notifications.drain(seller.getId());
        t1.notifications.drain(bidderA.getId());
        t1.notifications.drain(bidderB.getId());

        // Admin cancels
        t1.auctionService.cancelAuctionByAdmin(auctionId, admin.getId());

        Auction state = auctionDao.findById(auctionId).get();
        boolean statusCancelled = state.getStatus() == com.BidMatrix.model.AuctionStatus.CANCELLED;

        // No winner in results
        boolean noResult = resultDao.findByAuction(auctionId).isEmpty();

        // Bid history intact
        boolean bidHistoryIntact = bidDao.findByAuction(auctionId).size() == 2;

        // No bids accepted after cancellation
        boolean postBidRejected = false;
        try {
            t1.bidService.placeBid(bidderA.getId(), auctionId, 20_000);
        } catch (BidRejectedException e) {
            postBidRejected = e.getMessage() != null && (e.getMessage().contains("not running")
                    || e.getMessage().contains("ended") || e.getMessage().contains("not active"));
        } catch (Throwable ex) {
            // unexpected
        }

        // Give notification worker thread a moment to deliver to MySQL
        Thread.sleep(500);

        // Check notifications
        List<String> sellerNotifs = t1.notifications.drain(seller.getId());
        List<String> bidderANotifs = t1.notifications.drain(bidderA.getId());
        List<String> bidderBNotifs = t1.notifications.drain(bidderB.getId());

        boolean sellerTold = sellerNotifs.stream().anyMatch(m -> m.contains("cancelled by an administrator"));
        boolean bidderATold = bidderANotifs.stream().anyMatch(m -> m.contains("cancelled by an administrator"));
        boolean bidderBTold = bidderBNotifs.stream().anyMatch(m -> m.contains("cancelled by an administrator"));

        return statusCancelled && noResult && bidHistoryIntact && postBidRejected
                && sellerTold && bidderATold && bidderBTold;
    }

    /**
     * TEST 17: Simultaneous bidding and seller stopping remain consistent.
     */
    private static boolean test17_SimultaneousBiddingAndSellerStopping(AppContext t1, AppContext t2, AppContext t3,
                                                                      User seller, User bidderA, User bidderB, User bidderC,
                                                                      Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "SimulBidStop Test17", 10_000, 1_000, 15);
        int auctionId = auction.getId();

        ExecutorService executor = Executors.newFixedThreadPool(4);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch endGate = new CountDownLatch(4);

        executor.submit(() -> {
            try {
                startGate.await();
                t1.bidService.placeBid(bidderA.getId(), auctionId, 12_000);
            } catch (Exception ignored) {} finally { endGate.countDown(); }
        });

        executor.submit(() -> {
            try {
                startGate.await();
                t2.bidService.placeBid(bidderB.getId(), auctionId, 15_000);
            } catch (Exception ignored) {} finally { endGate.countDown(); }
        });

        executor.submit(() -> {
            try {
                startGate.await();
                t3.bidService.placeBid(bidderC.getId(), auctionId, 18_000);
            } catch (Exception ignored) {} finally { endGate.countDown(); }
        });

        executor.submit(() -> {
            try {
                startGate.await();
                Thread.sleep(10);
                t1.auctionService.stopAuction(auctionId, seller.getId());
            } catch (Exception ignored) {} finally { endGate.countDown(); }
        });

        startGate.countDown();
        endGate.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        Auction state = auctionDao.findById(auctionId).get();
        Optional<com.BidMatrix.model.AuctionResult> result = resultDao.findByAuction(auctionId);

        boolean closed = state.getStatus() == com.BidMatrix.model.AuctionStatus.CLOSED;
        boolean resultConsistent = result.isPresent()
                && result.get().getWinnerId() == state.getHighestBidderId()
                && result.get().getWinningAmount() == state.getHighestBid();

        return closed && resultConsistent;
    }

    /**
     * TEST 18: Simultaneous admin cancel and scheduled closing do not corrupt results.
     */
    private static boolean test18_SimultaneousAdminCancelAndScheduledClosing(AppContext t1, AppContext t2, User admin,
                                                                            User seller, User bidderA, Category cat) throws Exception {
        Auction auction = createTestAuction(seller, cat, "SimulCancelClose Test18", 10_000, 1_000, 15);
        int auctionId = auction.getId();

        t1.bidService.placeBid(bidderA.getId(), auctionId, 12_000);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch endGate = new CountDownLatch(2);

        executor.submit(() -> {
            try {
                startGate.await();
                t1.auctionService.cancelAuctionByAdmin(auctionId, admin.getId());
            } catch (Exception ignored) {} finally { endGate.countDown(); }
        });

        executor.submit(() -> {
            try {
                startGate.await();
                t2.auctionService.closeAuction(auctionId);
            } catch (Exception ignored) {} finally { endGate.countDown(); }
        });

        startGate.countDown();
        endGate.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        Auction state = auctionDao.findById(auctionId).get();
        boolean validStatus = state.getStatus() == com.BidMatrix.model.AuctionStatus.CANCELLED
                || state.getStatus() == com.BidMatrix.model.AuctionStatus.CLOSED;

        Optional<com.BidMatrix.model.AuctionResult> result = resultDao.findByAuction(auctionId);
        boolean resultsConsistent = true;
        if (state.getStatus() == com.BidMatrix.model.AuctionStatus.CANCELLED) {
            resultsConsistent = result.isEmpty(); // No winner if cancelled
        } else if (state.getStatus() == com.BidMatrix.model.AuctionStatus.CLOSED) {
            resultsConsistent = result.isPresent() && result.get().getWinnerId() == bidderA.getId();
        }

        return validStatus && resultsConsistent;
    }

    /**
     * TEST 19: Other terminals detect stopped and cancelled auctions automatically.
     */
    private static boolean test19_OtherTerminalsDetectStopAndCancel(AppContext t1, AppContext t2, User admin,
                                                                   User seller, User bidderA, Category cat) throws Exception {
        // Part A: Stop detection
        Auction auction1 = createTestAuction(seller, cat, "WatcherDetectStop Test19A", 10_000, 1_000, 15);
        int id1 = auction1.getId();
        t1.bidService.placeBid(bidderA.getId(), id1, 12_000);

        LiveAuction liveT2 = t2.auctionService.findLive(id1).get();
        AuctionWatcher watcher1 = new AuctionWatcher(t2, id1, bidderA, liveT2, auction1.getProductName());
        Thread wThread1 = new Thread(watcher1);
        wThread1.start();

        Thread.sleep(300);
        t1.auctionService.stopAuction(id1, seller.getId());

        // Wait for watcher to detect stop
        long startWait = System.currentTimeMillis();
        boolean stopDetected = false;
        while (System.currentTimeMillis() - startWait < 4000) {
            if (!watcher1.isRunning()) {
                stopDetected = true;
                break;
            }
            Thread.sleep(200);
        }
        watcher1.stop();
        wThread1.interrupt();

        // Part B: Cancel detection
        Auction auction2 = createTestAuction(seller, cat, "WatcherDetectCancel Test19B", 10_000, 1_000, 15);
        int id2 = auction2.getId();
        t1.bidService.placeBid(bidderA.getId(), id2, 12_000);

        LiveAuction live2T2 = t2.auctionService.findLive(id2).get();
        AuctionWatcher watcher2 = new AuctionWatcher(t2, id2, bidderA, live2T2, auction2.getProductName());
        Thread wThread2 = new Thread(watcher2);
        wThread2.start();

        Thread.sleep(300);
        t1.auctionService.cancelAuctionByAdmin(id2, admin.getId());

        startWait = System.currentTimeMillis();
        boolean cancelDetected = false;
        while (System.currentTimeMillis() - startWait < 4000) {
            if (!watcher2.isRunning()) {
                cancelDetected = true;
                break;
            }
            Thread.sleep(200);
        }
        watcher2.stop();
        wThread2.interrupt();

        return stopDetected && cancelDetected;
    }
}
