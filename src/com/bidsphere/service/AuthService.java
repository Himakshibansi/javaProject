package com.bidsphere.service;

import com.bidsphere.dao.UserDao;
import com.bidsphere.exception.AuthenticationException;
import com.bidsphere.exception.ValidationException;
import com.bidsphere.model.Role;
import com.bidsphere.model.User;
import com.bidsphere.util.PasswordUtil;
import com.bidsphere.util.Validator;

public class AuthService {
    private final UserDao userDao;

    public AuthService(UserDao userDao) { this.userDao = userDao; }

    /** Public registration: only BIDDER and SELLER accounts. Admins are created by the system. */
    public User register(String username, String email, String password, Role role) {
        if (role == Role.ADMIN) throw new ValidationException("Admin accounts cannot be self-registered.");
        String cleanName = Validator.username(username);
        String cleanEmail = Validator.email(email);
        Validator.password(password);
        if (userDao.findByUsername(cleanName).isPresent()) throw new ValidationException("That username is already taken.");
        if (userDao.emailExists(cleanEmail)) throw new ValidationException("That email is already registered.");
        int id = userDao.insert(cleanName, cleanEmail, PasswordUtil.hash(password), role);
        return userDao.findById(id).orElseThrow(() -> new IllegalStateException("User vanished after insert"));
    }

    /** The role chosen on the login screen must match the account's real role. */
    public User login(String username, String password, Role expectedRole) throws AuthenticationException {
        User user = userDao.findByUsername(username == null ? "" : username.trim())
                .orElseThrow(() -> new AuthenticationException("Invalid username or password."));
        if (!PasswordUtil.verify(password, user.getPasswordHash())) {
            throw new AuthenticationException("Invalid username or password.");
        }
        if (user.getRole() != expectedRole) {
            throw new AuthenticationException("This account is registered as " + user.getRole()
                    + ", not " + expectedRole + ".");
        }
        if (!user.isActive()) throw new AuthenticationException("This account has been deactivated by an admin.");
        return user;
    }
}
