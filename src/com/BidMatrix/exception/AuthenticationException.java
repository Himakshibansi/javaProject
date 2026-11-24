package com.BidMatrix.exception;

/** CHECKED: wrong username/password/role at login. */
public class AuthenticationException extends Exception {
    public AuthenticationException(String message) { super(message); }
}
