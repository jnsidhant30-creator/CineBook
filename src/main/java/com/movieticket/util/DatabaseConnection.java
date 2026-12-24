package com.movieticket.util;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

public class DatabaseConnection {

    private static final String PROPERTIES_FILE = "db.properties";
    private static final Properties properties = new Properties();

    static {
        loadProperties();
    }

    private static void loadProperties() {
        try (InputStream input = DatabaseConnection.class.getClassLoader().getResourceAsStream(PROPERTIES_FILE)) {
            if (input == null) {
                System.err.println("Sorry, unable to find " + PROPERTIES_FILE);
                return;
            }
            properties.load(input);
        } catch (IOException ex) {
            System.err.println("Error reading " + PROPERTIES_FILE);
            ex.printStackTrace();
        }
    }

    public static Connection getConnection() throws SQLException {
        return connect();
    }

    public static Connection getAssistantConnection() throws SQLException {
        return connect();
    }

    private static HikariDataSource pool;
    private static boolean stopped;

    // No driver initialization or socket creation until a background task requests a connection.
    private static synchronized HikariDataSource source() throws SQLException {
        if (stopped) throw new SQLException("Database connections have been closed");
        if (pool == null) pool = createPool(properties);
        return pool;
    }

    static HikariDataSource createPool(Properties settings) throws SQLException {
        String url = settings.getProperty("db.url");
        String user = settings.getProperty("db.username");
        String password = settings.getProperty("db.password");
        if (url == null || user == null || password == null) throw new SQLException("Missing database configuration");
        var config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(user);
        config.setPassword(password);
        config.setPoolName("CineBook");
        config.setMinimumIdle(0);
        config.setMaximumPoolSize(4);
        config.setConnectionTimeout(5000);
        config.setValidationTimeout(1500);
        config.setIdleTimeout(60000);
        config.setInitializationFailTimeout(-1);
        if (url.startsWith("jdbc:mysql:")) {
            config.addDataSourceProperty("connectTimeout", "4000");
            config.addDataSourceProperty("socketTimeout", "15000");
        }
        return new HikariDataSource(config);
    }

    private static Connection connect() throws SQLException {
        // Embedded fixtures have independent lifetimes, and must never borrow a production connection.
        String url = properties.getProperty("db.url","");
        if (url.startsWith("jdbc:h2:mem:"))
            return DriverManager.getConnection(url,properties.getProperty("db.username"),properties.getProperty("db.password"));
        try {
            return source().getConnection();
        } catch (RuntimeException invalid) {
            throw new SQLException("Database connection configuration unavailable");
        }
    }

    public static synchronized void shutdown() {
        stopped = true;
        if (pool != null) pool.close();
        pool = null;
    }

    public static void testConnection() {
        System.out.println("Testing JDBC Connection...");
        try (Connection conn = getConnection()) {
            if (conn != null) {
                System.out.println("Connection established successfully!");
                
                // Read basic metadata
                java.sql.DatabaseMetaData metaData = conn.getMetaData();
                System.out.println("Database Product Name: " + metaData.getDatabaseProductName());
                System.out.println("Database Product Version: " + metaData.getDatabaseProductVersion());
                System.out.println("JDBC Driver Name: " + metaData.getDriverName());
                System.out.println("JDBC Driver Version: " + metaData.getDriverVersion());
                
                // Simple query check
                try (java.sql.Statement stmt = conn.createStatement();
                     java.sql.ResultSet rs = stmt.executeQuery("SELECT 1")) {
                    if (rs.next()) {
                        System.out.println("SELECT 1 query executed successfully: " + rs.getInt(1));
                    }
                }
            } else {
                System.out.println("Failed to make connection!");
            }
        } catch (SQLException e) {
            System.err.println("Connection test failed!");
            e.printStackTrace();
        }
    }
    
    public static void main(String[] args) {
        testConnection();
    }
}
