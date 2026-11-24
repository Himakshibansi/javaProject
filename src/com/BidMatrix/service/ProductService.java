package com.BidMatrix.service;

import com.BidMatrix.dao.CategoryDao;
import com.BidMatrix.dao.ProductDao;
import com.BidMatrix.exception.ValidationException;
import com.BidMatrix.model.Category;
import com.BidMatrix.model.Product;
import com.BidMatrix.util.CsvUtil;
import com.BidMatrix.util.Validator;
import java.util.List;
import java.util.TreeSet;

public class ProductService {
    private final ProductDao productDao;
    private final CategoryDao categoryDao;

    public ProductService(ProductDao productDao, CategoryDao categoryDao) {
        this.productDao = productDao;
        this.categoryDao = categoryDao;
    }

    public List<Category> listCategories() { return categoryDao.findAll(); }

    public Product addProduct(int sellerId, int categoryId, String name, String description) {
        String cleanName = Validator.requireText(name, "Product name", 100);
        String cleanDesc = description == null ? "" : description.trim();
        if (cleanDesc.length() > 500) throw new ValidationException("Description must be at most 500 characters.");
        categoryDao.findById(categoryId).orElseThrow(() -> new ValidationException("Unknown category."));
        int id = productDao.insert(sellerId, categoryId, cleanName, cleanDesc);
        return productDao.findById(id).orElseThrow(() -> new IllegalStateException("Product vanished"));
    }

    public List<Product> listBySeller(int sellerId) { return productDao.findBySeller(sellerId); }

    /** Seller may only touch their own products. */
    public Product getOwned(int sellerId, int productId) {
        Product p = productDao.findById(productId).orElseThrow(() -> new ValidationException("No product with id " + productId));
        if (p.getSellerId() != sellerId) throw new ValidationException("That product belongs to another seller.");
        return p;
    }

    public void edit(int sellerId, int productId, String newName, String newDescription, int newCategoryId) {
        Product p = getOwned(sellerId, productId);
        p.setName(Validator.requireText(newName, "Product name", 100));
        p.setDescription(newDescription == null ? "" : newDescription.trim());
        categoryDao.findById(newCategoryId).orElseThrow(() -> new ValidationException("Unknown category."));
        p.setCategoryId(newCategoryId);
        productDao.update(p);
    }

    public void delete(int sellerId, int productId) {
        getOwned(sellerId, productId);
        if (productDao.hasAuctions(productId)) {
            throw new ValidationException("This product has been listed in an auction and cannot be deleted.");
        }
        productDao.delete(productId);
    }

    public void addCategory(String name) {
        if (!categoryDao.insertIfAbsent(Validator.requireText(name, "Category name", 60))) {
            throw new ValidationException("That category already exists.");
        }
    }

    /** Imports category names from a CSV/text file. Returns how many NEW categories were added. */
    public int importCategories(String fileName) {
        TreeSet<String> unique = new TreeSet<>(CsvUtil.readNames(fileName));   // TreeSet: no duplicates, sorted
        int added = 0;
        for (String name : unique) {
            if (name.length() <= 60 && categoryDao.insertIfAbsent(name)) added++;
        }
        return added;
    }
}
