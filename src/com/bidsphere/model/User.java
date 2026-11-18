package com.bidsphere.model;

/** Abstract base class. Admin / Seller / Bidder extend it and override getDashboardTitle(). */
public abstract class User {
    private final int id;
    private final String username;
    private String email;
    private String passwordHash;     // never the plain password
    private final Role role;
    private boolean active;

    protected User(int id, String username, String email, String passwordHash, Role role, boolean active) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.active = active;
    }

    public abstract String getDashboardTitle();     // runtime polymorphism

    public int getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public Role getRole() { return role; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    @Override
    public String toString() { return role + ":" + username + "(#" + id + ")"; }
}
