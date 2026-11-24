package com.BidMatrix.model;

public class Seller extends User {
    public Seller(int id, String username, String email, String passwordHash, boolean active) {
        super(id, username, email, passwordHash, Role.SELLER, active);
    }

    @Override
    public String getDashboardTitle() { return "SELLER DASHBOARD"; }
}
