package com.BidMatrix.exception;

/** UNCHECKED: bad user input (empty name, negative price...). Caught once, in the menus. */
public class ValidationException extends RuntimeException {
    public ValidationException(String message) { super(message); }
}
