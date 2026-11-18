package com.bidsphere.ui;

import com.bidsphere.concurrency.AuctionManager;
import com.bidsphere.concurrency.AuctionScheduler;
import com.bidsphere.concurrency.NotificationWorker;
import com.bidsphere.dao.AuctionDao;
import com.bidsphere.dao.BidDao;
import com.bidsphere.dao.CategoryDao;
import com.bidsphere.dao.ProductDao;
import com.bidsphere.dao.ResultDao;
import com.bidsphere.dao.UserDao;
import com.bidsphere.service.AuctionService;
import com.bidsphere.service.AuthService;
import com.bidsphere.service.BidService;
import com.bidsphere.service.NotificationService;
import com.bidsphere.service.ProductService;
import com.bidsphere.service.ReportService;
import com.bidsphere.service.UserService;
import com.bidsphere.util.DatabaseInitializer;

/**
 * Creates every object ONCE and wires them together ("manual dependency injection").
 * No global variables: menus receive this object and take what they need.
 */
public class AppContext {
    public final AuthService authService;
    public final UserService userService;
    public final ProductService productService;
    public final AuctionService auctionService;
    public final BidService bidService;
    public final ReportService reportService;
    public final NotificationService notifications;

    private final AuctionScheduler scheduler = new AuctionScheduler();
    private final NotificationWorker worker;
    private Thread schedulerThread;
    private Thread workerThread;

    public AppContext() {
        UserDao userDao = new UserDao();
        CategoryDao categoryDao = new CategoryDao();
        ProductDao productDao = new ProductDao();
        AuctionDao auctionDao = new AuctionDao();
        BidDao bidDao = new BidDao();
        ResultDao resultDao = new ResultDao();

        notifications = new NotificationService();
        worker = new NotificationWorker(notifications.getBuffer(), notifications);
        authService = new AuthService(userDao);
        userService = new UserService(userDao, authService);
        productService = new ProductService(productDao, categoryDao);
        auctionService = new AuctionService(auctionDao, productDao, bidDao, resultDao,
                new AuctionManager(), scheduler, notifications);
        bidService = new BidService(auctionService, auctionDao, bidDao, userDao, notifications);
        reportService = new ReportService(auctionDao, bidDao, resultDao, userDao);
    }

    public void start() {
        DatabaseInitializer.initialise();

        schedulerThread = new Thread(scheduler, "auction-scheduler");
        schedulerThread.setDaemon(true);                      // daemon: never keeps the JVM alive on its own
        schedulerThread.setPriority(Thread.NORM_PRIORITY + 1); // timers should fire promptly
        schedulerThread.start();

        workerThread = new Thread(worker, "notification-worker");
        workerThread.setDaemon(true);
        workerThread.start();

        auctionService.recover();                              // re-create timers for unfinished auctions
    }

    public void shutdown() {
        scheduler.stop();
        if (workerThread != null) workerThread.interrupt();     // null if start-up failed early
    }
}
