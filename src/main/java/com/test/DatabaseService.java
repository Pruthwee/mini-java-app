package com.test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Database service with hardcoded connection details - intentional containerization blockers
 */
public class DatabaseService {
    
    // BLOCKER: Hardcoded database connection details
    private static final String DB_HOST = System.getenv().getOrDefault("DB_HOST", "localhost");
    private static final String DB_PORT = System.getenv().getOrDefault("DB_PORT", "3306");
    private static final String DB_NAME = System.getenv().getOrDefault("DB_NAME", "mini_app_db");
    private static final String DB_URL = "jdbc:mysql://" + DB_HOST + ":" + DB_PORT + "/" + DB_NAME;
    private static final String DB_USERNAME = "root";
    private static final String DB_PASSWORD = "password123";
    
    // BLOCKER: Hardcoded cache server details
    private static final String REDIS_HOST = "127.0.0.1";
    private static final int REDIS_PORT = 6379;
    
    // BLOCKER: Hardcoded API endpoints
    private static final String EXTERNAL_API_URL = "http://api.example.com:8080/v1";
    private static final String PAYMENT_SERVICE_URL = "https://payment.internal.company.com/process";
    
    // HikariCP pool settings (times in milliseconds)
    private static final int POOL_MAX_SIZE = 20;
    private static final int POOL_MIN_IDLE = 5;
    private static final long POOL_CONNECTION_TIMEOUT_MS = 5000L;
    private static final long POOL_IDLE_TIMEOUT_MS = 600000L;
    private static final long POOL_MAX_LIFETIME_MS = 1800000L;
    
    private HikariDataSource dataSource;
    private Connection connection;
    
    public void connect() {
        try {
            System.out.println("Connecting to database...");
            
            // Connections come from a HikariCP pool, built on first use; the pool starts
            // without a connection (initializationFailTimeout -1), so a database that
            // cannot be reached fails here at getConnection, as the old connection did.
            if (dataSource == null) {
                HikariConfig config = new HikariConfig();
                config.setJdbcUrl(DB_URL);
                config.setUsername(DB_USERNAME);
                config.setPassword(DB_PASSWORD);
                config.setMaximumPoolSize(POOL_MAX_SIZE);
                config.setMinimumIdle(POOL_MIN_IDLE);
                config.setConnectionTimeout(POOL_CONNECTION_TIMEOUT_MS);
                config.setIdleTimeout(POOL_IDLE_TIMEOUT_MS);
                config.setMaxLifetime(POOL_MAX_LIFETIME_MS);
                config.setInitializationFailTimeout(-1);
                dataSource = new HikariDataSource(config);
            }
            connection = dataSource.getConnection();
            
            System.out.println("Connected to database: " + DB_URL);
            System.out.println("Using username: " + DB_USERNAME);
            
            // BLOCKER: Hardcoded cache connection
            connectToCache();
            
            // BLOCKER: Hardcoded external service URLs
            initializeExternalServices();
            
        } catch (SQLException e) {
            System.err.println("Database connection failed: " + e.getMessage());
        }
    }
    
    private void connectToCache() {
        // BLOCKER: Hardcoded Redis connection details
        System.out.println("Connecting to Redis cache at: " + REDIS_HOST + ":" + REDIS_PORT);
        // Simulate cache connection
    }
    
    private void initializeExternalServices() {
        // BLOCKER: Hardcoded external service URLs
        System.out.println("Initializing external API: " + EXTERNAL_API_URL);
        System.out.println("Initializing payment service: " + PAYMENT_SERVICE_URL);
    }
    
    public void executeQuery(String sql) {
        try {
            if (connection != null && !connection.isClosed()) {
                PreparedStatement stmt = connection.prepareStatement(sql);
                // BLOCKER: Hardcoded query timeout
                stmt.setQueryTimeout(30);
                
                System.out.println("Executing query: " + sql);
                stmt.execute();
                stmt.close();
            }
        } catch (SQLException e) {
            System.err.println("Query execution failed: " + e.getMessage());
        }
    }
    
    public void disconnect() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                System.out.println("Database connection closed");
            }
        } catch (SQLException e) {
            System.err.println("Failed to close database connection: " + e.getMessage());
        }
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}