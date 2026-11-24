package com.BidMatrix.model;

import java.time.LocalDateTime;

/** Database view of an auction. Comparable: natural order = ends soonest first. */
public class Auction implements Comparable<Auction> {
    private final int id;
    private final int productId;
    private final String productName;
    private final String categoryName;
    private final int sellerId;
    private final String sellerName;
    private final long startingPrice;
    private final long minIncrement;
    private final LocalDateTime startTime;
    private final LocalDateTime endTime;
    private AuctionStatus status;
    private long highestBid;            // 0 = no bids yet
    private int highestBidderId;        // 0 = nobody
    private String highestBidderName;

    public Auction(int id, int productId, String productName, String categoryName, int sellerId,
                   String sellerName, long startingPrice, long minIncrement, LocalDateTime startTime,
                   LocalDateTime endTime, AuctionStatus status, long highestBid, int highestBidderId,
                   String highestBidderName) {
        this.id = id;
        this.productId = productId;
        this.productName = productName;
        this.categoryName = categoryName;
        this.sellerId = sellerId;
        this.sellerName = sellerName;
        this.startingPrice = startingPrice;
        this.minIncrement = minIncrement;
        this.startTime = startTime;
        this.endTime = endTime;
        this.status = status;
        this.highestBid = highestBid;
        this.highestBidderId = highestBidderId;
        this.highestBidderName = highestBidderName;
    }

    public long getMinimumNextBid() { return highestBidderId == 0 ? startingPrice : highestBid + minIncrement; }

    public int getId() { return id; }
    public int getProductId() { return productId; }
    public String getProductName() { return productName; }
    public String getCategoryName() { return categoryName; }
    public int getSellerId() { return sellerId; }
    public String getSellerName() { return sellerName; }
    public long getStartingPrice() { return startingPrice; }
    public long getMinIncrement() { return minIncrement; }
    public LocalDateTime getStartTime() { return startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public AuctionStatus getStatus() { return status; }
    public long getHighestBid() { return highestBid; }
    public int getHighestBidderId() { return highestBidderId; }
    public String getHighestBidderName() { return highestBidderName; }

    @Override
    public int compareTo(Auction other) { return endTime.compareTo(other.endTime); }
}
