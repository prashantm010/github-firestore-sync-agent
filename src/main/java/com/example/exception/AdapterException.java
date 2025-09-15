package com.example.exception;

import lombok.Getter;

/**
 * When our target system adapters (like JIRA, Trello) run into problems.
 * Each adapter can throw this with specific details about what went wrong.
 */
@Getter
public class AdapterException extends Exception {
    
    private final String adapterName;
    private final String targetSystemId;
    private final String operation;
    
    public AdapterException(String message) {
        super(message);
        this.adapterName = null;
        this.targetSystemId = null;
        this.operation = null;
    }
    
    public AdapterException(String message, Throwable cause) {
        super(message, cause);
        this.adapterName = null;
        this.targetSystemId = null;
        this.operation = null;
    }
    
    public AdapterException(String message, String adapterName) {
        super(message);
        this.adapterName = adapterName;
        this.targetSystemId = null;
        this.operation = null;
    }
    
    public AdapterException(String message, String adapterName, String operation) {
        super(message);
        this.adapterName = adapterName;
        this.targetSystemId = null;
        this.operation = operation;
    }
    
    public AdapterException(String message, String adapterName, String operation, String targetSystemId) {
        super(message);
        this.adapterName = adapterName;
        this.targetSystemId = targetSystemId;
        this.operation = operation;
    }
    
    public AdapterException(String message, Throwable cause, String adapterName) {
        super(message, cause);
        this.adapterName = adapterName;
        this.targetSystemId = null;
        this.operation = null;
    }
    
    public AdapterException(String message, Throwable cause, String adapterName, String operation) {
        super(message, cause);
        this.adapterName = adapterName;
        this.targetSystemId = null;
        this.operation = operation;
    }
    
    @Override
    public String getMessage() {
        StringBuilder msg = new StringBuilder(super.getMessage());
        
        if (adapterName != null) {
            msg.append(" [Adapter: ").append(adapterName).append("]");
        }
        
        if (operation != null) {
            msg.append(" (Operation: ").append(operation).append(")");
        }
        
        if (targetSystemId != null) {
            msg.append(" [Target ID: ").append(targetSystemId).append("]");
        }
        
        return msg.toString();
    }
    
    /**
     * Factory methods for common adapter problems
     */
    public static AdapterException initializationFailed(String adapterName, Throwable cause) {
        return new AdapterException(
            "Failed to initialize adapter",
            cause,
            adapterName,
            "initialization"
        );
    }
    
    public static AdapterException connectionFailed(String adapterName, String targetSystemUrl) {
        return new AdapterException(
            "Cannot connect to target system: " + targetSystemUrl,
            adapterName,
            "connection"
        );
    }
    
    public static AdapterException authenticationFailed(String adapterName) {
        return new AdapterException(
            "Authentication failed - check your credentials",
            adapterName,
            "authentication"
        );
    }
    
    public static AdapterException transformationFailed(String adapterName, Long githubIssueId, Throwable cause) {
        return new AdapterException(
            "Failed to transform GitHub issue #" + githubIssueId,
            cause,
            adapterName,
            "transformation"
        );
    }
}
