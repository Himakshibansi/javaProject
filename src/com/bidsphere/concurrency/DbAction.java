package com.bidsphere.concurrency;

import java.sql.SQLException;

/** Functional interface: a piece of database work passed to LiveAuction as a lambda. */
@FunctionalInterface
public interface DbAction {
    void run() throws SQLException;
}
