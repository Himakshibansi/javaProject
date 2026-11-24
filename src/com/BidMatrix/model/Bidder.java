package com.BidMatrix.model;

public class Bidder extends User {
    public Bidder(int id, String username, String email, String passwordHash, boolean active) {
        super(id, username, email, passwordHash, Role.BIDDER, active);
    }

    @Override
    public String getDashboardTitle() { return "BIDDER DASHBOARD"; }
}
