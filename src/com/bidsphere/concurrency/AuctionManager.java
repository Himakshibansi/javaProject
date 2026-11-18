package com.bidsphere.concurrency;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Registry of currently running auctions. The map is shared by many threads, so access is synchronized. */
public class AuctionManager {
    private final Map<Integer, LiveAuction> live = new HashMap<>();

    public synchronized void register(LiveAuction auction) { live.put(auction.getId(), auction); }

    public synchronized Optional<LiveAuction> find(int auctionId) { return Optional.ofNullable(live.get(auctionId)); }

    public synchronized void remove(int auctionId) { live.remove(auctionId); }
}
