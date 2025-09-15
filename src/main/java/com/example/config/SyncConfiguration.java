package com.example.config;

import com.example.exception.ConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Configuration class for managing sync agent settings.
 * Loads configuration from properties file and environment variables.
 */
public class SyncConfiguration {
    
    private final Properties properties;
    
    // GitHub Configuration
    private final String githubToken;
    private final String githubBaseUrl;
    private final int maxIssuesPerSync;
    private final String githubRepository;
    
    // Firestore Configuration
    private final String firestoreProjectId;
    private final String firestoreCollectionName;
    private final String serviceAccountKeyPath;
    
    // Retry Configuration
    private final int maxRetries;
    private final int retryDelaySeconds;
    private final int requestTimeoutSeconds;
    
    public SyncConfiguration() throws IOException {
        this.properties = loadProperties();
        
        // GitHub settings
        this.githubToken = getRequiredProperty("github.token");
        this.githubBaseUrl = getPropertyWithDefault("github.base.url", "https://api.github.com");
        this.maxIssuesPerSync = Integer.parseInt(getPropertyWithDefault("github.max.issues", "5"));
        this.githubRepository = getRequiredProperty("github.repository");
        
        // Firestore settings
        this.firestoreProjectId = getRequiredProperty("firestore.project.id");
        this.firestoreCollectionName = getPropertyWithDefault("firestore.collection.name", "github_issues");
        this.serviceAccountKeyPath = getRequiredProperty("firestore.service.account.key.path");
        
        // Retry settings
        this.maxRetries = Integer.parseInt(getPropertyWithDefault("retry.max.attempts", "3"));
        this.retryDelaySeconds = Integer.parseInt(getPropertyWithDefault("retry.delay.seconds", "2"));
        this.requestTimeoutSeconds = Integer.parseInt(getPropertyWithDefault("request.timeout.seconds", "30"));
    }
    
    private Properties loadProperties() throws IOException {
        Properties props = new Properties();
        
        // Load from classpath
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (input != null) {
                props.load(input);
            }
        }
        
        return props;
    }
    
    private String getRequiredProperty(String key) {
        String value = System.getenv(key.replace(".", "_").toUpperCase());
        if (value == null) {
            value = properties.getProperty(key);
        }
        
        if (value == null || value.trim().isEmpty()) {
            throw new ConfigurationException("Required property '" + key + "' is not set. " +
                    "Set it in application.properties or as environment variable: " + 
                    key.replace(".", "_").toUpperCase(), key);
        }
        
        return value.trim();
    }
    
    private String getPropertyWithDefault(String key, String defaultValue) {
        String value = System.getenv(key.replace(".", "_").toUpperCase());
        if (value == null) {
            value = properties.getProperty(key, defaultValue);
        }
        return value.trim();
    }
    
    // Getters
    public String getGithubToken() {
        return githubToken;
    }
    
    public String getGithubBaseUrl() {
        return githubBaseUrl;
    }
    
    public int getMaxIssuesPerSync() {
        return maxIssuesPerSync;
    }
    
    public String getFirestoreProjectId() {
        return firestoreProjectId;
    }
    
    public String getFirestoreCollectionName() {
        return firestoreCollectionName;
    }
    
    public String getServiceAccountKeyPath() {
        return serviceAccountKeyPath;
    }
    
    public int getMaxRetries() {
        return maxRetries;
    }
    
    public int getRetryDelaySeconds() {
        return retryDelaySeconds;
    }
    
    public int getRequestTimeoutSeconds() {
        return requestTimeoutSeconds;
    }
    
    public String getGithubRepository() {
        return githubRepository;
    }
}
