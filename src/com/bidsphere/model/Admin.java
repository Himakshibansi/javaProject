package com.bidsphere.model;

public class Admin extends User {
    public Admin(int id, String username, String email, String passwordHash, boolean active) {
        super(id, username, email, passwordHash, Role.ADMIN, active);
    }

    @Override
    public String getDashboardTitle() { return "ADMIN DASHBOARD"; }
}
