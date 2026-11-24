package com.BidMatrix.util;

import com.BidMatrix.exception.DatabaseException;
import java.io.FileInputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * JDBC architecture: our code -> DriverManager -> MySQL driver (jar in lib/) -> MySQL server.
 * Settings are read from config/db.properties with a FileInputStream (File handling).
 */
public final class DBConnection {
    private static final String CONFIG_FILE = "config/db.properties";
    private static Properties config;      // loaded once, then only read

    private DBConnection() { }

    private static synchronized Properties config() {
        if (config == null) {
            Properties p = new Properties();
            try (FileInputStream in = new FileInputStream(CONFIG_FILE)) {
                p.load(in);
            } catch (IOException e) {
                throw new DatabaseException("Cannot read " + CONFIG_FILE
                        + " (run the program from the project folder).", e);
            }
            config = p;
        }
        return config;
    }

    /** Every caller gets its own Connection and must close it (use try-with-resources). */
    public static Connection getConnection() throws SQLException {
        Properties p = config();
        return DriverManager.getConnection(p.getProperty("db.url"), p.getProperty("db.user"),
                p.getProperty("db.password", ""));
    }
}
