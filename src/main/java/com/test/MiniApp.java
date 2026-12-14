package com.test;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.Properties;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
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
    
    // Configuration lives in AWS Systems Manager Parameter Store under APP_PARAMETER_PATH
    // The log file object lives in the S3 bucket APP_S3_BUCKET, under the key APP_LOG_S3_KEY
    private static final String DEFAULT_LOG_S3_KEY = "mini-app.log";
    
    public static void main(String[] args) {
        System.out.println("Starting Mini Java Application...");
        
        MiniApp app = new MiniApp();
        app.initializeApplication();
        app.startServer();
    }
    
    private void initializeApplication() {
        // BLOCKER: Reading from hardcoded absolute path
        loadConfiguration();
        
        // BLOCKER: Writing to hardcoded absolute path
        initializeLogging();
        
        // Initialize database connection with hardcoded values
        DatabaseService dbService = new DatabaseService();
        dbService.connect();
    }
    
    private void loadConfiguration() {
        try {
            String parameterPath = System.getenv("APP_PARAMETER_PATH");
            if (parameterPath != null && !parameterPath.isEmpty()) {
                Properties props = new Properties();
                try (SsmClient ssmClient = SsmClient.create()) {
                    GetParametersByPathRequest request = GetParametersByPathRequest.builder()
                            .path(parameterPath)
                            .recursive(true)
                            .withDecryption(true)
                            .build();
                    for (GetParametersByPathResponse page : ssmClient.getParametersByPathPaginator(request)) {
                        for (Parameter parameter : page.parameters()) {
                            String key = parameter.name().startsWith(parameterPath)
                                    ? parameter.name().substring(parameterPath.length())
                                    : parameter.name();
                            while (key.startsWith("/")) {
                                key = key.substring(1);
                            }
                            props.setProperty(key, parameter.value());
                        }
                    }
                }
                System.out.println("Configuration loaded from: " + parameterPath);
            } else {
                System.out.println("Warning: Configuration not found, APP_PARAMETER_PATH is not set");
            }
        } catch (SdkException e) {
            System.err.println("Failed to load configuration: " + e.getMessage());
        }
    }
    
    private void initializeLogging() {
        try {
            String bucket = System.getenv("APP_S3_BUCKET");
            if (bucket == null || bucket.isEmpty()) {
                throw new IOException("APP_S3_BUCKET is not set");
            }
            String logKey = System.getenv().getOrDefault("APP_LOG_S3_KEY", DEFAULT_LOG_S3_KEY);
            
            try (S3Client s3Client = S3Client.create()) {
                boolean exists;
                try {
                    s3Client.headObject(HeadObjectRequest.builder().bucket(bucket).key(logKey).build());
                    exists = true;
                } catch (NoSuchKeyException e) {
                    exists = false;
                }
                if (!exists) {
                    s3Client.putObject(PutObjectRequest.builder().bucket(bucket).key(logKey).build(),
                            RequestBody.empty());
                }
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