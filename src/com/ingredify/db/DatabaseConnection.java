package com.ingredify.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Manages MySQL JDBC connections using configuration from db.properties.
 */
public class DatabaseConnection {
    private static final Path[] CONFIG_CANDIDATES = {
        Path.of("db.properties"),
        Path.of("java-console", "db.properties")
    };

    private static String url;
    private static String user;
    private static String password;
    private static boolean initialized = false;

    private static synchronized void init() throws IOException {
        if (initialized) return;

        Properties props = new Properties();
        for (Path candidate : CONFIG_CANDIDATES) {
            if (Files.exists(candidate)) {
                try (InputStream in = Files.newInputStream(candidate)) {
                    props.load(in);
                }
                break;
            }
        }

        url = props.getProperty(
            "db.url",
            "jdbc:mysql://localhost:3306/ingredify_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
        ).trim();
        user = props.getProperty("db.user", "root").trim();
        password = props.getProperty("db.password", "").trim();

        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new IOException("MySQL JDBC Driver not found on classpath. Include lib/mysql-connector-j-8.4.0.jar.", e);
        }
        initialized = true;
    }

    public static Connection getConnection() throws SQLException {
        try {
            init();
        } catch (IOException e) {
            throw new SQLException("Failed to load database configuration: " + e.getMessage(), e);
        }
        return DriverManager.getConnection(url, user, password);
    }

    /**
     * Queries MySQL via JDBC to verify the live database name and server version.
     */
    public static String getDatabaseStatusSummary() throws SQLException {
        String sql = "SELECT DATABASE(), VERSION()";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return "MySQL " + rs.getString(2) + " (" + rs.getString(1) + ") via JDBC";
            }
            return "MySQL via JDBC";
        }
    }

    public static String getUrl() {
        return url;
    }
}
