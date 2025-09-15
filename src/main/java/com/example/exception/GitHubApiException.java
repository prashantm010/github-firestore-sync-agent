package com.example.exception;

import lombok.Getter;

/**
 * When something goes wrong talking to GitHub's API.
 * Could be network issues, rate limits, bad tokens, etc.
 */
@Getter
public class GitHubApiException extends RuntimeException {
    
    private final int statusCode;
    private final String responseBody;
    private final String repositoryName;
    
    public GitHubApiException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
        this.responseBody = null;
        this.repositoryName = null;
    }
    
    public GitHubApiException(String message, int statusCode, String responseBody) {
        super(message);
        this.statusCode = statusCode;
        this.responseBody = responseBody;
        this.repositoryName = null;
    }
    
    public GitHubApiException(String message, int statusCode, String responseBody, String repositoryName) {
        super(message);
        this.statusCode = statusCode;
        this.responseBody = responseBody;
        this.repositoryName = repositoryName;
    }
    
    public GitHubApiException(String message, Throwable cause) {
        super(message, cause);
        this.statusCode = -1;
        this.responseBody = null;
        this.repositoryName = null;
    }
    
    public GitHubApiException(String message, Throwable cause, String repositoryName) {
        super(message, cause);
        this.statusCode = -1;
        this.responseBody = null;
        this.repositoryName = repositoryName;
    }
    
    @Override
    public String getMessage() {
        StringBuilder msg = new StringBuilder(super.getMessage());
        
        if (repositoryName != null) {
            msg.append(" (Repository: ").append(repositoryName).append(")");
        }
        
        if (statusCode > 0) {
            msg.append(" [HTTP ").append(statusCode).append("]");
        }
        
        return msg.toString();
    }
    
    /**
     * Quick check if this was a rate limiting error
     */
    public boolean isRateLimited() {
        return statusCode == 403 || statusCode == 429;
    }
    
    /**
     * Quick check if this was an authentication problem
     */
    public boolean isAuthenticationError() {
        return statusCode == 401;
    }
    
    /**
     * Quick check if the repository wasn't found
     */
    public boolean isRepositoryNotFound() {
        return statusCode == 404;
    }
}
