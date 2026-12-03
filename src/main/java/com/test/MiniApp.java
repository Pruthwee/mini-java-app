package com.test;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.HashMap;
import java.util.Map;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathRequest;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathResponse;
import software.amazon.awssdk.services.ssm.model.Parameter;

/**
 * Mini Java Application with intentional containerization blockers for testing
 */
public class MiniApp {
    
    // BLOCKER: Hardcoded port number
    private static final int SERVER_PORT = 8080;
    
    // Configuration file and log file live in Amazon S3 (bucket from APP_S3_BUCKET)
    private static final String DEFAULT_CONFIG_S3_KEY = "config/app.properties";
    private static final String DEFAULT_LOG_S3_KEY = "logs/mini-app.log";
    
    private S3Client s3Client;
    
    public static void main(String[] args) {
        System.out.println("Starting Mini Java Application...");
        
        MiniApp app = new MiniApp();
        try {
            app.initializeApplication();
            app.startServer();
        } finally {
            app.close();
        }
    }
    
    private void initializeApplication() {
        // Reading the configuration from AWS (Parameter Store and S3)
        loadConfiguration();
        
        // Initializing the log file object in S3
        initializeLogging();
        
        // Initialize database connection with hardcoded values
        DatabaseService dbService = new DatabaseService();
        dbService.connect();
    }
    
    private S3Client s3() {
        if (s3Client == null) {
            s3Client = S3Client.create();
        }
        return s3Client;
    }
    
    private void close() {
        if (s3Client != null) {
            s3Client.close();
            s3Client = null;
        }
    }
    
    private static String bucket() throws IOException {
        String bucket = System.getenv("APP_S3_BUCKET");
        if (bucket == null || bucket.isEmpty()) {
            throw new IOException("APP_S3_BUCKET is not set");
        }
        return bucket;
    }
    
    private boolean objectExists(String bucket, String key) {
        try {
            s3().headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }
    
    private void loadConfiguration() {
        try {
            // Configuration values come from Parameter Store under APP_PARAMETER_PATH
            Map<String, String> config = new HashMap<>();
            String parameterPath = System.getenv("APP_PARAMETER_PATH");
            if (parameterPath != null && !parameterPath.isEmpty()) {
                try (SsmClient ssm = SsmClient.create()) {
                    GetParametersByPathRequest request = GetParametersByPathRequest.builder()
                            .path(parameterPath)
                            .recursive(true)
                            .withDecryption(true)
                            .build();
                    for (GetParametersByPathResponse page : ssm.getParametersByPathPaginator(request)) {
                        for (Parameter parameter : page.parameters()) {
                            config.put(parameter.name().substring(parameterPath.length()), parameter.value());
                        }
                    }
                }
                System.out.println("Configuration loaded from parameter path: " + parameterPath);
            }
            
            // The configuration file object in S3
            String bucket = bucket();
            String configKey = System.getenv().getOrDefault("CONFIG_S3_KEY", DEFAULT_CONFIG_S3_KEY);
            if (objectExists(bucket, configKey)) {
                s3().getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(configKey).build());
                System.out.println("Configuration loaded from: s3://" + bucket + "/" + configKey);
            } else {
                System.out.println("Warning: Configuration file not found at: s3://" + bucket + "/" + configKey);
            }
        } catch (IOException | SdkException e) {
            System.err.println("Failed to load configuration: " + e.getMessage());
        }
    }
    
    private void initializeLogging() {
        try {
            // The log file is an object in S3 (no local directory is needed)
            String bucket = bucket();
            String logKey = System.getenv().getOrDefault("LOG_S3_KEY", DEFAULT_LOG_S3_KEY);
            if (!objectExists(bucket, logKey)) {
                s3().putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(logKey)
                        .contentType("text/plain")
                        .build(), RequestBody.empty());
            }
            
            System.out.println("Logging initialized at: s3://" + bucket + "/" + logKey);
        } catch (IOException | SdkException e) {
            System.err.println("Failed to initialize logging: " + e.getMessage());
        }
    }
    
    private void startServer() {
        try {
            // BLOCKER: Hardcoded port number
            ServerSocket serverSocket = new ServerSocket(SERVER_PORT);
            System.out.println("Server started on port: " + SERVER_PORT);
            System.out.println("Server ready to accept connections...");
            
            // Simulate server running
            Thread.sleep(1000);
            serverSocket.close();
            
        } catch (Exception e) {
            System.err.println("Failed to start server: " + e.getMessage());
        }
    }
}
