package com.example.exception;

import lombok.Getter;
import java.util.List;
import java.util.ArrayList;

/**
 * When our configuration is messed up - missing tokens, bad file paths, etc.
 * This helps users figure out what they need to fix.
 */
@Getter
public class ConfigurationException extends RuntimeException {
    
    private final String configKey;
    private final List<String> suggestions;
    
    public ConfigurationException(String message) {
        super(message);
        this.configKey = null;
        this.suggestions = new ArrayList<>();
    }
    
    public ConfigurationException(String message, String configKey) {
        super(message);
        this.configKey = configKey;
        this.suggestions = new ArrayList<>();
    }
    
    public ConfigurationException(String message, String configKey, List<String> suggestions) {
        super(message);
        this.configKey = configKey;
        this.suggestions = suggestions != null ? new ArrayList<>(suggestions) : new ArrayList<>();
    }
    
    public ConfigurationException(String message, Throwable cause) {
        super(message, cause);
        this.configKey = null;
        this.suggestions = new ArrayList<>();
    }
    
    public ConfigurationException(String message, Throwable cause, String configKey) {
        super(message, cause);
        this.configKey = configKey;
        this.suggestions = new ArrayList<>();
    }
    
    /**
     * Add a helpful suggestion for fixing this config issue
     */
    public ConfigurationException withSuggestion(String suggestion) {
        this.suggestions.add(suggestion);
        return this;
    }
    
    @Override
    public String getMessage() {
        StringBuilder msg = new StringBuilder(super.getMessage());
        
        if (configKey != null) {
            msg.append(" (Config key: ").append(configKey).append(")");
        }
        
        if (!suggestions.isEmpty()) {
            msg.append("\n\nSuggestions:");
            for (int i = 0; i < suggestions.size(); i++) {
                msg.append("\n  ").append(i + 1).append(". ").append(suggestions.get(i));
            }
        }
        
        return msg.toString();
    }
    
    /**
     * Quick factory methods for common config problems
     */
    public static ConfigurationException missingRequired(String configKey) {
        return new ConfigurationException(
            "Required configuration is missing: " + configKey,
            configKey
        ).withSuggestion("Set environment variable: " + configKey.replace(".", "_").toUpperCase())
         .withSuggestion("Or add to application.properties: " + configKey + "=<value>");
    }
    
    public static ConfigurationException invalidValue(String configKey, String value, String expectedFormat) {
        return new ConfigurationException(
            "Invalid value for " + configKey + ": " + value,
            configKey
        ).withSuggestion("Expected format: " + expectedFormat);
    }
    
    public static ConfigurationException fileNotFound(String configKey, String filePath) {
        return new ConfigurationException(
            "File not found: " + filePath,
            configKey
        ).withSuggestion("Check if the file path is correct")
         .withSuggestion("Make sure the file exists and is readable")
         .withSuggestion("Use absolute path to avoid confusion");
    }
}
