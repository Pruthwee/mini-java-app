package com.test;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;

/**
 * Database service with hardcoded connection details - intentional containerization blockers
 */
public class DatabaseService {
    
    // Database settings come from DB_HOST, DB_PORT, DB_NAME and DB_USER; point DB_HOST at the RDS Proxy endpoint
    private static final String DB_HOST = System.getenv().getOrDefault("DB_HOST", "localhost");
    private static final String DB_PORT = System.getenv().getOrDefault("DB_PORT", "3306");
    private static final String DB_NAME = System.getenv().getOrDefault("DB_NAME", "mini_app_db");
    private static final String DB_URL = "jdbc:mysql://" + DB_HOST + ":" + DB_PORT + "/" + DB_NAME;
    private static final String DB_USERNAME = System.getenv().getOrDefault("DB_USER", "root");
    
    // Connection pool settings (milliseconds)
    private static final int POOL_MAX_SIZE = 10;
    private static final long POOL_CONNECTION_TIMEOUT_MS = 5000L;
    private static final long POOL_INITIALIZATION_FAIL_TIMEOUT_MS = -1L;
    
    // BLOCKER: Hardcoded cache server details
    private static final String REDIS_HOST = "127.0.0.1";
    private static final int REDIS_PORT = 6379;
    
    // BLOCKER: Hardcoded API endpoints
    private static final String EXTERNAL_API_URL = "http://api.example.com:8080/v1";
    private static final String PAYMENT_SERVICE_URL = "https://payment.internal.company.com/process";
    
    private Connection connection;
    private HikariDataSource dataSource;
    
    public void connect() {
        try {
            System.out.println("Connecting to database...");
            
            // Connection comes from a pooled DataSource built on first use
            if (dataSource == null) {
                dataSource = createDataSource();
            }
            connection = dataSource.getConnection();
            
            System.out.println("Connected to database: " + DB_URL);
            System.out.println("Using username: " + dataSource.getUsername());
            
            // BLOCKER: Hardcoded cache connection
            connectToCache();
            
            // BLOCKER: Hardcoded external service URLs
            initializeExternalServices();
            
        } catch (SQLException e) {
            System.err.println("Database connection failed: " + e.getMessage());
        } catch (SdkException e) {
            System.err.println("Database connection failed: " + e.getMessage());
        }
    }
    
    private HikariDataSource createDataSource() throws SQLException {
        String secretName = System.getenv("DB_SECRET_NAME");
        if (secretName == null || secretName.isEmpty()) {
            throw new SQLException("DB_SECRET_NAME is not set");
        }
        
        String secretString;
        try (SecretsManagerClient secretsClient = SecretsManagerClient.create()) {
            secretString = secretsClient
                    .getSecretValue(GetSecretValueRequest.builder().secretId(secretName).build())
                    .secretString();
        }
        if (secretString == null) {
            throw new SQLException("Database secret has no string value");
        }
        
        JsonNode secret;
        try {
            secret = new ObjectMapper().readTree(secretString);
        } catch (IOException e) {
            throw new SQLException("Database secret is not valid JSON");
        }
        if (secret == null || !secret.hasNonNull("password")) {
            throw new SQLException("Database secret has no password");
        }
        
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(DB_URL);
        config.setUsername(secret.path("username").asText(DB_USERNAME));
        config.setPassword(secret.get("password").asText());
        config.setMaximumPoolSize(POOL_MAX_SIZE);
        config.setConnectionTimeout(POOL_CONNECTION_TIMEOUT_MS);
        config.setInitializationFailTimeout(POOL_INITIALIZATION_FAIL_TIMEOUT_MS);
        return new HikariDataSource(config);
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