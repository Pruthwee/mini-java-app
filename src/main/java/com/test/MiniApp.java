package com.test;

import java.net.ServerSocket;
import java.util.Properties;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathRequest;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathResponse;
import software.amazon.awssdk.services.ssm.model.Parameter;
import software.amazon.awssdk.services.ssm.model.SsmException;

/**
 * Mini Java Application with intentional containerization blockers for testing
 */
public class MiniApp {
    
    // BLOCKER: Hardcoded port number
    private static final int SERVER_PORT = 8080;
    
    // Log storage moved to Amazon S3 (cr-java-0063)
    private static final String LOG_S3_KEY = "mini-app.log";
    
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
            // Configuration is now read from AWS Systems Manager Parameter Store (cr-java-0070)
            // This also replaces the java.io.File usage (cr-java-0063) with Parameter Store
            String paramPath = System.getenv().getOrDefault("APP_PARAMETER_PATH", "/app/config/");
            SsmClient ssmClient = SsmClient.create();
            try {
                GetParametersByPathRequest request = GetParametersByPathRequest.builder()
                        .path(paramPath)
                        .recursive(true)
                        .withDecryption(true)
                        .build();
                GetParametersByPathResponse response = ssmClient.getParametersByPath(request);
                Properties props = new Properties();
                for (Parameter param : response.parameters()) {
                    String key = param.name().substring(param.name().lastIndexOf('/') + 1);
                    props.setProperty(key, param.value());
                }
                System.out.println("Configuration loaded from Parameter Store path: " + paramPath);
            } catch (SsmException e) {
                System.out.println("Warning: Configuration not found in Parameter Store path: " + paramPath);
            }
        } catch (SdkException e) {
            System.err.println("Failed to load configuration: " + e.getMessage());
        }
    }
    
    private void initializeLogging() {
        try {
            // Log initialization moved to Amazon S3 (cr-java-0063)
            String bucketName = System.getenv("APP_S3_BUCKET");
            String logKey = System.getenv().getOrDefault("APP_LOG_S3_KEY", LOG_S3_KEY);
            if (bucketName == null || bucketName.isEmpty()) {
                System.out.println("Warning: Log bucket not set, skipping S3 log initialization");
                return;
            }
            S3Client s3Client = S3Client.create();
            PutObjectRequest putRequest = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(logKey)
                    .contentType("text/plain")
                    .build();
            s3Client.putObject(putRequest, RequestBody.fromString(""));
            System.out.println("Logging initialized at S3 bucket: " + bucketName + ", key: " + logKey);
        } catch (SdkException e) {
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