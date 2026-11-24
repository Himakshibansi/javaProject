package com.BidMatrix.model;

import java.time.LocalDateTime;

public class AuctionResult {
    private final int auctionId;
    private final String productName;
    private final String sellerName;
    private final int winnerId;          // 0 = no winner
    private final String winnerName;
    private final long winningAmount;
    private final LocalDateTime closedAt;

    public AuctionResult(int auctionId, String productName, String sellerName, int winnerId,
                         String winnerName, long winningAmount, LocalDateTime closedAt) {
        this.auctionId = auctionId;
        this.productName = productName;
        this.sellerName = sellerName;
        this.winnerId = winnerId;
        this.winnerName = winnerName;
        this.winningAmount = winningAmount;
        this.closedAt = closedAt;
    }

    public int getAuctionId() { return auctionId; }
    public String getProductName() { return productName; }
    public String getSellerName() { return sellerName; }
    public int getWinnerId() { return winnerId; }
    public String getWinnerName() { return winnerName; }
    public long getWinningAmount() { return winningAmount; }
    public LocalDateTime getClosedAt() { return closedAt; }
    public boolean hasWinner() { return winnerId != 0; }
}
