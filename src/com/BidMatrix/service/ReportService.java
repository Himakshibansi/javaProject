package com.BidMatrix.service;

import com.BidMatrix.dao.AuctionDao;
import com.BidMatrix.dao.BidDao;
import com.BidMatrix.dao.ResultDao;
import com.BidMatrix.dao.UserDao;
import com.BidMatrix.model.Auction;
import com.BidMatrix.model.AuctionResult;
import com.BidMatrix.model.AuctionStatus;
import com.BidMatrix.model.Bid;
import com.BidMatrix.model.Role;
import com.BidMatrix.util.CsvUtil;
import com.BidMatrix.util.Formatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Reports built with the Stream API. */
public class ReportService {
    private final AuctionDao auctionDao;
    private final BidDao bidDao;
    private final ResultDao resultDao;
    private final UserDao userDao;

    public ReportService(AuctionDao auctionDao, BidDao bidDao, ResultDao resultDao, UserDao userDao) {
        this.auctionDao = auctionDao;
        this.bidDao = bidDao;
        this.resultDao = resultDao;
        this.userDao = userDao;
    }

    /** Label -> value, in the order we want to print them (LinkedHashMap keeps insertion order). */
    public Map<String, String> statistics() {
        Map<String, String> stats = new LinkedHashMap<>();
        Map<Role, Long> usersByRole = new TreeMap<>(userDao.findAll().stream()
                .collect(Collectors.groupingBy(u -> u.getRole(), Collectors.counting())));
        stats.put("Users by role", usersByRole.toString());

        List<Auction> auctions = auctionDao.findAll();
        Map<AuctionStatus, Long> byStatus = new TreeMap<>(auctions.stream()
                .collect(Collectors.groupingBy(Auction::getStatus, Collectors.counting())));
        stats.put("Auctions by status", byStatus.toString());

        List<Bid> bids = bidDao.findAll();
        stats.put("Total bids placed", String.valueOf(bids.size()));

        List<AuctionResult> sold = resultDao.findAll().stream().filter(AuctionResult::hasWinner).collect(Collectors.toList());
        long total = sold.stream().mapToLong(AuctionResult::getWinningAmount).sum();
        stats.put("Auctions sold", String.valueOf(sold.size()));
        stats.put("Total sales value", Formatter.money(total));
        stats.put("Average sale price", sold.isEmpty() ? "-" : Formatter.money(total / sold.size()));

        Map<String, Long> bidCounts = bids.stream().collect(Collectors.groupingBy(Bid::getBidderName, Collectors.counting()));
        String busiest = bidCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(3)
                .map(e -> e.getKey() + " (" + e.getValue() + " bids)")
                .collect(Collectors.joining(", "));
        stats.put("Most active bidders", busiest.isEmpty() ? "-" : busiest);
        return stats;
    }

    /** Highest-value sales. skip() + limit() = simple pagination. */
    public List<AuctionResult> topSales(int limit, int skip) {
        return resultDao.findAll().stream()
                .filter(AuctionResult::hasWinner)
                .sorted(Comparator.comparingLong(AuctionResult::getWinningAmount).reversed())
                .skip(skip)
                .limit(limit)
                .collect(Collectors.toList());
    }

    /** Names of everyone who bid, in the order they first bid (LinkedHashSet = unique + keeps order). */
    public Set<String> distinctBidders(int auctionId) {
        return bidDao.findByAuction(auctionId).stream()
                .sorted(Comparator.comparing(Bid::getPlacedAt))
                .map(Bid::getBidderName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    // ---- CSV exports ----

    public int exportAuctions(String file) {
        return CsvUtil.export(file,
                new String[]{"id", "product", "category", "seller", "status", "start_price", "highest_bid", "highest_bidder", "start", "end"},
                auctionDao.findAll(),
                (Auction a) -> new String[]{String.valueOf(a.getId()), a.getProductName(), a.getCategoryName(), a.getSellerName(),
                        a.getStatus().name(), String.valueOf(a.getStartingPrice()), String.valueOf(a.getHighestBid()),
                        a.getHighestBidderName(), a.getStartTime().toString(), a.getEndTime().toString()});
    }

    public int exportBids(String file) {
        return CsvUtil.export(file, new String[]{"auction_id", "product", "bidder", "amount", "placed_at"},
                bidDao.findAll(),
                (Bid b) -> new String[]{String.valueOf(b.getAuctionId()), b.getProductName(), b.getBidderName(),
                        String.valueOf(b.getAmount()), b.getPlacedAt().toString()});
    }

    public int exportResults(String file) {
        return CsvUtil.export(file, new String[]{"auction_id", "product", "seller", "winner", "amount", "closed_at"},
                resultDao.findAll(),
                (AuctionResult r) -> new String[]{String.valueOf(r.getAuctionId()), r.getProductName(), r.getSellerName(),
                        r.getWinnerName(), String.valueOf(r.getWinningAmount()), r.getClosedAt().toString()});
    }
}
