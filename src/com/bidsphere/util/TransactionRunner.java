package com.bidsphere.util;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Transaction template: all statements inside 'work' succeed together (commit)
 * or none of them do (rollback). Written once, reused by every service.
 */
public final class TransactionRunner {
    private TransactionRunner() { }

    public static void run(ConnectionWork work) throws SQLException {
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);              // start a transaction
            try {
                work.run(con);
                con.commit();
            } catch (SQLException | RuntimeException e) {
                con.rollback();                    // undo everything done so far
                throw e;
            }
        }                                          // try-with-resources closes the connection
    }
}
