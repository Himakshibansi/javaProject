package com.BidMatrix.service;

import com.BidMatrix.dao.UserDao;
import com.BidMatrix.exception.DatabaseException;
import com.BidMatrix.exception.ValidationException;
import com.BidMatrix.model.Role;
import com.BidMatrix.model.User;
import com.BidMatrix.util.PasswordUtil;
import com.BidMatrix.util.Validator;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;
import java.util.UUID;

public class UserService {
    private final UserDao userDao;
    private final AuthService authService;

    public UserService(UserDao userDao, AuthService authService) {
        this.userDao = userDao;
        this.authService = authService;
    }

    public List<User> listUsers() { return userDao.findAll(); }

    public User refresh(User user) { return userDao.findById(user.getId()).orElse(user); }

    public void updateEmail(User user, String newEmail) {
        String clean = Validator.email(newEmail);
        if (!clean.equalsIgnoreCase(user.getEmail()) && userDao.emailExists(clean)) {
            throw new ValidationException("That email is already registered.");
        }
        userDao.updateProfile(user.getId(), clean, user.getPasswordHash());
        user.setEmail(clean);
    }

    public void changePassword(User user, String oldPassword, String newPassword) {
        if (!PasswordUtil.verify(oldPassword, user.getPasswordHash())) {
            throw new ValidationException("Current password is incorrect.");
        }
        Validator.password(newPassword);
        String hash = PasswordUtil.hash(newPassword);
        userDao.updateProfile(user.getId(), user.getEmail(), hash);
        user.setPasswordHash(hash);
    }

    public void setActive(int userId, boolean active, User admin) {
        if (userId == admin.getId()) throw new ValidationException("You cannot deactivate your own account.");
        userDao.findById(userId).orElseThrow(() -> new ValidationException("No user with id " + userId));
        userDao.setActive(userId, active);
    }

    public void delete(int userId, User admin) {
        if (userId == admin.getId()) throw new ValidationException("You cannot delete your own account.");
        userDao.findById(userId).orElseThrow(() -> new ValidationException("No user with id " + userId));
        try {
            userDao.delete(userId);
        } catch (DatabaseException e) {
            if (e.getCause() instanceof SQLIntegrityConstraintViolationException) {
                throw new ValidationException("This user has products or bids, so it cannot be deleted. Deactivate instead.");
            }
            throw e;
        }
    }

    /** Used by the simulation: returns the bot user, creating it on first use. */
    public User getOrCreateBot(String botName) {
        return userDao.findByUsername(botName).orElseGet(() ->
                authService.register(botName, botName + "@bots.local", UUID.randomUUID().toString(), Role.BIDDER));
    }
}
