package com.test;

import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.Properties;

import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathRequest;
import software.amazon.awssdk.services.ssm.model.Parameter;

/**
 * Mini Java Application with intentional containerization blockers for testing
 */
public class MiniApp {
    
    private static final int DEFAULT_SERVER_PORT = 8080;

    // Port the application listens on: PORT, with the old port as default
    private static final int SERVER_PORT = readPort();
    
    // S3 object keys that take the place of the old absolute file paths
    // (bucket from APP_S3_BUCKET; keys from CONFIG_S3_KEY and LOG_S3_KEY)
    private static final String CONFIG_S3_KEY = System.getenv().getOrDefault("CONFIG_S3_KEY", "config/app.properties");
    private static final String LOG_S3_KEY = System.getenv().getOrDefault("LOG_S3_KEY", "logs/mini-app.log");

    // Timeouts of the AWS SDK clients, in milliseconds
    private static final long CONNECT_TIMEOUT_MS = 5000;
    private static final long SOCKET_TIMEOUT_MS = 30000;
    private static final long API_CALL_TIMEOUT_MS = 60000;
    private static final long API_CALL_ATTEMPT_TIMEOUT_MS = 20000;

    // Clients are built lazily, on first use
    private S3Client s3Client;
    private SsmClient ssmClient;
    
    public static void main(String[] args) {
        System.out.println("Starting Mini Java Application...");
        
        MiniApp app = new MiniApp();
        try {
            app.initializeApplication();
            app.startServer();
        } finally {
            app.closeClients();
        }
    }

    private static int readPort() {
        String value = System.getenv("PORT");
        if (value != null && !value.trim().isEmpty()) {
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                System.err.println("Invalid PORT value, using default port " + DEFAULT_SERVER_PORT);
            }
        }
        return DEFAULT_SERVER_PORT;
    }

    private ClientOverrideConfiguration overrideConfiguration() {
        return ClientOverrideConfiguration.builder()
                .apiCallTimeout(Duration.ofMillis(API_CALL_TIMEOUT_MS))
                .apiCallAttemptTimeout(Duration.ofMillis(API_CALL_ATTEMPT_TIMEOUT_MS))
                .build();
    }

    private ApacheHttpClient.Builder httpClientBuilder() {
        return ApacheHttpClient.builder()
                .connectionTimeout(Duration.ofMillis(CONNECT_TIMEOUT_MS))
                .socketTimeout(Duration.ofMillis(SOCKET_TIMEOUT_MS));
    }

    private S3Client getS3Client() {
        if (s3Client == null) {
            s3Client = S3Client.builder()
                    .httpClientBuilder(httpClientBuilder())
                    .overrideConfiguration(overrideConfiguration())
                    .build();
        }
        return s3Client;
    }

    private SsmClient getSsmClient() {
        if (ssmClient == null) {
            ssmClient = SsmClient.builder()
                    .httpClientBuilder(httpClientBuilder())
                    .overrideConfiguration(overrideConfiguration())
                    .build();
        }
        return ssmClient;
    }

    private void closeClients() {
        try {
            if (s3Client != null) {
                s3Client.close();
            }
            if (ssmClient != null) {
                ssmClient.close();
            }
        } catch (SdkException e) {
            System.err.println("Failed to close AWS clients: " + e.getMessage());
        }
    }
    
    private void initializeApplication() {
        // Reading the configuration from S3 and Parameter Store
        loadConfiguration();
        
        // Writing the log file object to S3
        initializeLogging();
        
        // Initialize database connection with hardcoded values
        DatabaseService dbService = new DatabaseService();
        dbService.connect();
    }
    
    private void loadConfiguration() {
        String bucket = System.getenv("APP_S3_BUCKET");
        String location = "s3://" + bucket + "/" + CONFIG_S3_KEY;
        try {
            Properties props = new Properties();
            boolean found = false;
            if (bucket != null && !bucket.isEmpty()) {
                GetObjectRequest request = GetObjectRequest.builder()
                        .bucket(bucket)
                        .key(CONFIG_S3_KEY)
                        .build();
                try (InputStream in = getS3Client().getObject(request)) {
                    props.load(in);
                    found = true;
                } catch (NoSuchKeyException e) {
                    found = false;
                }
            }
            if (found) {
                System.out.println("Configuration loaded from: " + location);
            } else {
                System.out.println("Warning: Configuration file not found at: " + location);
            }

            // Configuration values kept in AWS Systems Manager Parameter Store
            String parameterPath = System.getenv("APP_PARAMETER_PATH");
            if (parameterPath != null && !parameterPath.isEmpty()) {
                String prefix = parameterPath.endsWith("/") ? parameterPath : parameterPath + "/";
                GetParametersByPathRequest parametersRequest = GetParametersByPathRequest.builder()
                        .path(parameterPath)
                        .recursive(true)
                        .withDecryption(true)
                        .build();
                int count = 0;
                for (software.amazon.awssdk.services.ssm.model.GetParametersByPathResponse page
                        : getSsmClient().getParametersByPathPaginator(parametersRequest)) {
                    for (Parameter parameter : page.parameters()) {
                        String name = parameter.name();
                        String key = name.startsWith(prefix) ? name.substring(prefix.length()) : name;
                        props.setProperty(key, parameter.value());
                        count++;
                    }
                }
                System.out.println("Configuration loaded from Parameter Store path: " + parameterPath
                        + " (" + count + " parameters)");
            }
        } catch (IOException e) {
            System.err.println("Failed to load configuration: " + e.getMessage());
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

            // Create the (empty) log file object when it does not exist yet
            try {
                getS3Client().headObject(HeadObjectRequest.builder()
                        .bucket(bucket)
                        .key(LOG_S3_KEY)
                        .build());
            } catch (NoSuchKeyException e) {
                getS3Client().putObject(PutObjectRequest.builder()
                                .bucket(bucket)
                                .key(LOG_S3_KEY)
                                .contentType("text/plain")
                                .build(),
                        RequestBody.fromBytes(new byte[0]));
            }
            
            System.out.println("Logging initialized at: s3://" + bucket + "/" + LOG_S3_KEY);
        } catch (IOException e) {
            System.err.println("Failed to initialize logging: " + e.getMessage());
        } catch (SdkException e) {
            System.err.println("Failed to initialize logging: " + e.getMessage());
        }
    }
    
    private void startServer() {
        try {
            // Port from PORT, default 8080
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
