package com.BidMatrix.util;

import com.BidMatrix.exception.ValidationException;

/** Input rules in one place (no duplicated checks in services). */
public final class Validator {
    private Validator() { }

    public static String requireText(String value, String field, int maxLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new ValidationException(field + " cannot be empty.");
        }
        String trimmed = value.trim();     // Strings are immutable: trim() returns a NEW String
        if (trimmed.length() > maxLength) {
            throw new ValidationException(field + " must be at most " + maxLength + " characters.");
        }
        return trimmed;
    }

    public static String username(String value) {
        String u = requireText(value, "Username", 20);
        if (!u.matches("[A-Za-z0-9_]{3,20}")) {
            throw new ValidationException("Username must be 3-20 letters, digits or underscores.");
        }
        return u;
    }

    public static String email(String value) {
        String e = requireText(value, "Email", 100);
        if (!e.matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$")) {
            throw new ValidationException("Email format is invalid.");
        }
        return e;
    }

    public static String password(String value) {
        if (value == null || value.length() < 6) {
            throw new ValidationException("Password must be at least 6 characters.");
        }
        return value;
    }

    public static long positiveAmount(long value, String field) {
        if (value <= 0) {
            throw new ValidationException(field + " must be greater than zero.");
        }
        return value;
    }
}
