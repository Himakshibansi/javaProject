package com.BidMatrix.concurrency;

import com.BidMatrix.exception.BidRejectedException;
import java.sql.SQLException;

/** Functional interface: a piece of database work passed to LiveAuction as a lambda. */
@FunctionalInterface
public interface DbAction {
    void run() throws SQLException, BidRejectedException;
}
