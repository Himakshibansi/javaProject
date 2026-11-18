package com.bidsphere.model;

import java.time.LocalDateTime;

/** One accepted bid. Immutable. */
public class Bid {
    private final int id;
    private final int auctionId;
    private final String productName;   // filled by JOIN queries (for history screens)
    private final int bidderId;
    private final String bidderName;
    private final long amount;
    private final LocalDateTime placedAt;

    public Bid(int id, int auctionId, String productName, int bidderId, String bidderName,
               long amount, LocalDateTime placedAt) {
        this.id = id;
        this.auctionId = auctionId;
        this.productName = productName;
        this.bidderId = bidderId;
        this.bidderName = bidderName;
        this.amount = amount;
        this.placedAt = placedAt;
    }

    public int getId() { return id; }
    public int getAuctionId() { return auctionId; }
    public String getProductName() { return productName; }
    public int getBidderId() { return bidderId; }
    public String getBidderName() { return bidderName; }
    public long getAmount() { return amount; }
    public LocalDateTime getPlacedAt() { return placedAt; }
}
