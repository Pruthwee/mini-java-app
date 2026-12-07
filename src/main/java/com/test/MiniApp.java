package com.test;

import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.util.Properties;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathRequest;

/**
 * Mini Java Application with intentional containerization blockers for testing
 */
public class MiniApp {
    
    // BLOCKER: Hardcoded port number
    private static final int SERVER_PORT = 8080;
    
    // S3 object keys (bucket from APP_S3_BUCKET) that took the place of the local files
    private static final String CONFIG_FILE_PATH = envOrDefault("CONFIG_S3_KEY", "config/app.properties");
    private static final String LOG_FILE_PATH = envOrDefault("LOG_S3_KEY", "logs/mini-app.log");

    // Clients are built lazily on first use, inside the old try blocks
    private S3Client s3Client;
    private SsmClient ssmClient;
    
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
        closeClients();
        
        // Initialize database connection with hardcoded values
        DatabaseService dbService = new DatabaseService();
        dbService.connect();
    }
    
    private static String envOrDefault(String name, String defaultValue) {
        String value = System.getenv(name);
        return (value == null || value.isEmpty()) ? defaultValue : value;
    }
    
    private S3Client s3() {
        if (s3Client == null) {
            s3Client = S3Client.create();
        }
        return s3Client;
    }
    
    private SsmClient ssm() {
        if (ssmClient == null) {
            ssmClient = SsmClient.create();
        }
        return ssmClient;
    }
    
    private void closeClients() {
        if (s3Client != null) {
            s3Client.close();
            s3Client = null;
        }
        if (ssmClient != null) {
            ssmClient.close();
            ssmClient = null;
        }
    }
    
    private void loadConfiguration() {
        try {
            Properties props = new Properties();
            boolean found = false;
            
            // Configuration object in S3 (bucket from APP_S3_BUCKET, key from CONFIG_S3_KEY)
            String bucket = System.getenv("APP_S3_BUCKET");
            if (bucket != null && !bucket.isEmpty()) {
                GetObjectRequest getRequest = GetObjectRequest.builder()
                        .bucket(bucket)
                        .key(CONFIG_FILE_PATH)
                        .build();
                try (InputStream in = s3().getObject(getRequest)) {
                    props.load(in);
                    found = true;
                } catch (NoSuchKeyException e) {
                    found = false;
                }
            }
            
            // Configuration values in Parameter Store (path from APP_PARAMETER_PATH), read recursively with decryption
            String parameterPath = System.getenv("APP_PARAMETER_PATH");
            if (parameterPath != null && !parameterPath.isEmpty()) {
                String prefix = parameterPath.endsWith("/") ? parameterPath : parameterPath + "/";
                GetParametersByPathRequest request = GetParametersByPathRequest.builder()
                        .path(parameterPath)
                        .recursive(true)
                        .withDecryption(true)
                        .build();
                ssm().getParametersByPathPaginator(request).stream()
                        .flatMap(response -> response.parameters().stream())
                        .forEach(param -> props.setProperty(
                                param.name().startsWith(prefix) ? param.name().substring(prefix.length()) : param.name(),
                                param.value()));
                found = true;
            }
            
            if (found) {
                System.out.println("Configuration loaded from: " + describeConfigSource(bucket, parameterPath));
            } else {
                System.out.println("Warning: Configuration not found at: " + describeConfigSource(bucket, parameterPath));
            }
        } catch (IOException | SdkException e) {
            System.err.println("Failed to load configuration: " + e.getMessage());
        }
    }
    
    private static String describeConfigSource(String bucket, String parameterPath) {
        StringBuilder source = new StringBuilder();
        if (bucket != null && !bucket.isEmpty()) {
            source.append("s3://").append(bucket).append('/').append(CONFIG_FILE_PATH);
        }
        if (parameterPath != null && !parameterPath.isEmpty()) {
            if (source.length() > 0) {
                source.append(", ");
            }
            source.append("parameter store ").append(parameterPath);
        }
        return source.length() > 0 ? source.toString() : CONFIG_FILE_PATH;
    }
    
    private void initializeLogging() {
        try {
            // Log object in S3 (bucket from APP_S3_BUCKET, key from LOG_S3_KEY), created empty when missing
            String bucket = System.getenv("APP_S3_BUCKET");
            if (bucket == null || bucket.isEmpty()) {
                throw new IOException("APP_S3_BUCKET is not set");
            }
            
            try {
                s3().headObject(HeadObjectRequest.builder()
                        .bucket(bucket)
                        .key(LOG_FILE_PATH)
                        .build());
            } catch (NoSuchKeyException e) {
                s3().putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(LOG_FILE_PATH)
                        .build(), RequestBody.empty());
            }
            
            System.out.println("Logging initialized at: s3://" + bucket + "/" + LOG_FILE_PATH);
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