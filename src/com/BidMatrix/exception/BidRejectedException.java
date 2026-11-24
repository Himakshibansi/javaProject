package com.BidMatrix.exception;

/** CHECKED: a rejected bid is a normal business outcome, callers must handle it. */
public class BidRejectedException extends Exception {
    public BidRejectedException(String reason) { super(reason); }
}
