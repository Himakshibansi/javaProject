package com.BidMatrix.model;

public class Product {
    private final int id;
    private final int sellerId;
    private int categoryId;
    private String categoryName;     // filled by JOIN queries
    private String name;
    private String description;

    public Product(int id, int sellerId, int categoryId, String categoryName, String name, String description) {
        this.id = id;
        this.sellerId = sellerId;
        this.categoryId = categoryId;
        this.categoryName = categoryName;
        this.name = name;
        this.description = description;
    }

    public int getId() { return id; }
    public int getSellerId() { return sellerId; }
    public int getCategoryId() { return categoryId; }
    public void setCategoryId(int categoryId) { this.categoryId = categoryId; }
    public String getCategoryName() { return categoryName; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
