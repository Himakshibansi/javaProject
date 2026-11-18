package com.bidsphere.exception;

/** UNCHECKED wrapper for SQLException so the upper layers aren't cluttered with try/catch. */
public class DatabaseException extends RuntimeException {
    public DatabaseException(String message, Throwable cause) { super(message, cause); }
}
