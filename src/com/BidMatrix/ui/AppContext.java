package com.BidMatrix.ui;

import com.BidMatrix.concurrency.AuctionManager;
import com.BidMatrix.concurrency.AuctionScheduler;
import com.BidMatrix.concurrency.NotificationWorker;
import com.BidMatrix.dao.AuctionDao;
import com.BidMatrix.dao.BidDao;
import com.BidMatrix.dao.CategoryDao;
import com.BidMatrix.dao.ProductDao;
import com.BidMatrix.dao.ResultDao;
import com.BidMatrix.dao.UserDao;
import com.BidMatrix.service.AuctionService;
import com.BidMatrix.service.AuthService;
import com.BidMatrix.service.BidService;
import com.BidMatrix.service.NotificationService;
import com.BidMatrix.service.ProductService;
import com.BidMatrix.service.ReportService;
import com.BidMatrix.service.UserService;
import com.BidMatrix.util.DatabaseInitializer;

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
