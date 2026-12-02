package com.test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;

/**
 * Database service with hardcoded connection details - intentional containerization blockers
 */
public class DatabaseService {
    
    // Database location from DB_HOST, DB_PORT and DB_NAME, with the old values as defaults
    private static final String DB_HOST = System.getenv().getOrDefault("DB_HOST", "localhost");
    private static final String DB_PORT = System.getenv().getOrDefault("DB_PORT", "3306");
    private static final String DB_NAME = System.getenv().getOrDefault("DB_NAME", "mini_app_db");
    private static final String DB_URL = "jdbc:mysql://" + DB_HOST + ":" + DB_PORT + "/" + DB_NAME;
    
    // Timeouts, in milliseconds
    private static final long JDBC_CONNECT_TIMEOUT_MS = 5000;
    private static final long JDBC_SOCKET_TIMEOUT_MS = 30000;
    private static final long POOL_CONNECTION_TIMEOUT_MS = 5000;
    private static final long AWS_CONNECT_TIMEOUT_MS = 5000;
    private static final long AWS_SOCKET_TIMEOUT_MS = 30000;
    private static final long AWS_API_CALL_TIMEOUT_MS = 60000;
    private static final long AWS_API_CALL_ATTEMPT_TIMEOUT_MS = 20000;
    private static final int DB_POOL_MAX_SIZE = 20;
    
    // BLOCKER: Hardcoded cache server details
    private static final String REDIS_HOST = "127.0.0.1";
    private static final int REDIS_PORT = readRedisPort();
    
    // BLOCKER: Hardcoded API endpoints
    private static final String EXTERNAL_API_URL = "http://api.example.com:8080/v1";
    private static final String PAYMENT_SERVICE_URL = "https://payment.internal.company.com/process";
    
    private Connection connection;
    private HikariDataSource dataSource;
    
    private static int readRedisPort() {
        String value = System.getenv("REDIS_PORT");
        if (value != null && !value.trim().isEmpty()) {
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                System.err.println("Invalid REDIS_PORT value, using default port 6379");
            }
        }
        return 6379;
    }
    
    public void connect() {
        try {
            System.out.println("Connecting to database...");
            
            // BLOCKER: Hardcoded JDBC driver
            Class.forName("com.mysql.cj.jdbc.Driver");
            
            // Connection from a HikariCP pool; the credentials come from AWS Secrets Manager
            connection = getDataSource().getConnection();
            
            System.out.println("Connected to database: " + DB_URL);
            System.out.println("Using credentials from AWS Secrets Manager");
            
            // BLOCKER: Hardcoded cache connection
            connectToCache();
            
            // BLOCKER: Hardcoded external service URLs
            initializeExternalServices();
            
        } catch (ClassNotFoundException e) {
            System.err.println("Database driver not found: " + e.getMessage());
        } catch (SQLException e) {
            System.err.println("Database connection failed: " + e.getMessage());
        } catch (SdkException e) {
            System.err.println("Database connection failed: " + e.getMessage());
        }
    }
    
    /** Builds the pool on first use. Credentials are read from the secret named by DB_SECRET_NAME. */
    private HikariDataSource getDataSource() throws SQLException {
        if (dataSource == null) {
            String secretName = System.getenv("DB_SECRET_NAME");
            if (secretName == null || secretName.isEmpty()) {
                throw new SQLException("DB_SECRET_NAME is not set");
            }
            
            String secretString;
            try (SecretsManagerClient secrets = SecretsManagerClient.builder()
                    .httpClientBuilder(ApacheHttpClient.builder()
                            .connectionTimeout(Duration.ofMillis(AWS_CONNECT_TIMEOUT_MS))
                            .socketTimeout(Duration.ofMillis(AWS_SOCKET_TIMEOUT_MS)))
                    .overrideConfiguration(ClientOverrideConfiguration.builder()
                            .apiCallTimeout(Duration.ofMillis(AWS_API_CALL_TIMEOUT_MS))
                            .apiCallAttemptTimeout(Duration.ofMillis(AWS_API_CALL_ATTEMPT_TIMEOUT_MS))
                            .build())
                    .build()) {
                secretString = secrets.getSecretValue(GetSecretValueRequest.builder()
                        .secretId(secretName)
                        .build()).secretString();
            }
            
            JsonNode secret;
            try {
                secret = new ObjectMapper().readTree(secretString);
            } catch (Exception e) {
                throw new SQLException("Database secret is not valid JSON");
            }
            if (secret == null || !secret.hasNonNull("username") || !secret.hasNonNull("password")) {
                throw new SQLException("Database secret has no username or password");
            }
            
            HikariConfig config = new HikariConfig();
            config.setJdbcUrl(DB_URL);
            config.setUsername(secret.get("username").asText());
            config.setPassword(secret.get("password").asText());
            config.setMaximumPoolSize(DB_POOL_MAX_SIZE);
            config.setConnectionTimeout(POOL_CONNECTION_TIMEOUT_MS);
            // The pool starts without a connection; the first use fails where the old connect failed
            config.setInitializationFailTimeout(-1);
            config.addDataSourceProperty("connectTimeout", String.valueOf(JDBC_CONNECT_TIMEOUT_MS));
            config.addDataSourceProperty("socketTimeout", String.valueOf(JDBC_SOCKET_TIMEOUT_MS));
            dataSource = new HikariDataSource(config);
        }
        return dataSource;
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
            if (dataSource != null && !dataSource.isClosed()) {
                dataSource.close();
            }
        } catch (SQLException e) {
            System.err.println("Failed to close database connection: " + e.getMessage());
        }
    }
}
