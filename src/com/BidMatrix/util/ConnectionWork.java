package com.BidMatrix.util;

import java.sql.Connection;
import java.sql.SQLException;

/** Functional interface: database work that runs inside ONE transaction. */
@FunctionalInterface
public interface ConnectionWork {
    void run(Connection con) throws SQLException;
}
