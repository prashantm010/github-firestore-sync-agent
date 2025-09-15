package com.example.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Central place for handling all our custom exceptions.
 * Helps us respond appropriately and give users helpful error messages.
 */
public class ExceptionHandler {
    
    private static final Logger logger = LoggerFactory.getLogger(ExceptionHandler.class);
    
    /**
     * Handle any exception and provide user-friendly guidance
     */
    public static void handleException(Throwable ex, String context) {
        logger.error("Error in {}: {}", context, ex.getMessage(), ex);
        
        if (ex instanceof GitHubApiException) {
            handleGitHubApiException((GitHubApiException) ex);
        } else if (ex instanceof FirestoreException) {
            handleFirestoreException((FirestoreException) ex);
        } else if (ex instanceof ConfigurationException) {
            handleConfigurationException((ConfigurationException) ex);
        } else if (ex instanceof AdapterException) {
            handleAdapterException((AdapterException) ex);
        } else if (ex instanceof RetryExhaustedException) {
            handleRetryExhaustedException((RetryExhaustedException) ex);
        } else if (ex instanceof ValidationException) {
            handleValidationException((ValidationException) ex);
        } else if (ex instanceof SyncException) {
            handleGenericSyncException((SyncException) ex);
        } else {
            handleGenericException(ex);
        }
    }
    
    private static void handleGitHubApiException(GitHubApiException ex) {
        logger.error("GitHub API Error: {}", ex.getMessage());
        
        if (ex.isAuthenticationError()) {
            logger.error("🔑 GitHub Authentication Problem:");
            logger.error("Your GitHub token is invalid or expired.");
            logger.error("Solutions:");
            logger.error("  1. Check your GITHUB_TOKEN environment variable");
            logger.error("  2. Generate a new personal access token at https://github.com/settings/tokens");
            logger.error("  3. Make sure the token has 'repo' scope permissions");
            
        } else if (ex.isRateLimited()) {
            logger.error("⏰ GitHub Rate Limit Hit:");
            logger.error("You've made too many requests to GitHub API.");
            logger.error("Solutions:");
            logger.error("  1. Wait a few minutes and try again");
            logger.error("  2. Reduce the number of issues you sync at once");
            logger.error("  3. Consider using authenticated requests (they have higher limits)");
            
        } else if (ex.isRepositoryNotFound()) {
            logger.error("📁 Repository Not Found:");
            logger.error("The repository '{}' doesn't exist or you don't have access.", ex.getRepositoryName());
            logger.error("Solutions:");
            logger.error("  1. Check the repository name format: 'owner/repo'");
            logger.error("  2. Make sure the repository is public or you have access");
            logger.error("  3. Verify the repository exists on GitHub");
            
        } else {
            logger.error("🌐 GitHub API Error:");
            logger.error("HTTP {}: {}", ex.getStatusCode(), ex.getMessage());
            if (ex.getResponseBody() != null) {
                logger.error("Details: {}", ex.getResponseBody());
            }
        }
    }
    
    private static void handleFirestoreException(FirestoreException ex) {
        logger.error("Firestore Error: {}", ex.getMessage());
        
        logger.error("🔥 Firestore Database Error:");
        logger.error("{}", ex.getMessage());
        logger.error("Possible Solutions:");
        logger.error("  1. Check your internet connection");
        logger.error("  2. Verify your service account key file exists and is valid");
        logger.error("  3. Make sure Firestore API is enabled in your Google Cloud project");
        logger.error("  4. Check if your service account has Firestore permissions");
        
        if (ex.getOperation() != null) {
            logger.error("  5. The '{}' operation failed - check Firestore console", ex.getOperation());
        }
    }
    
    private static void handleConfigurationException(ConfigurationException ex) {
        logger.error("Configuration Error: {}", ex.getMessage());
        
        logger.error("⚙️ Configuration Problem:");
        logger.error("{}", ex.getMessage());
        
        if (!ex.getSuggestions().isEmpty()) {
            logger.error("💡 Here's how to fix it:");
            for (String suggestion : ex.getSuggestions()) {
                logger.error("  • {}", suggestion);
            }
        }
    }
    
    private static void handleAdapterException(AdapterException ex) {
        logger.error("Adapter Error: {}", ex.getMessage());
        
        logger.error("🔌 Target System Adapter Error:");
        logger.error("Problem with {} adapter: {}", ex.getAdapterName(), ex.getMessage());
        logger.error("General Solutions:");
        logger.error("  1. Check your target system credentials");
        logger.error("  2. Verify network connectivity to the target system");
        logger.error("  3. Make sure the target system is available");
        logger.error("  4. Check adapter configuration parameters");
    }
    
    private static void handleRetryExhaustedException(RetryExhaustedException ex) {
        logger.error("Retry Exhausted: {}", ex.getMessage());
        
        logger.error("🔄 All Retry Attempts Failed:");
        logger.error("Operation '{}' failed after {} attempts", ex.getOperation(), ex.getActualAttempts());
        logger.error("Total time spent: {}ms", ex.getTotalRetryDurationMs());
        logger.error("This usually indicates:");
        logger.error("  1. Network connectivity issues");
        logger.error("  2. Target system is down or overloaded");
        logger.error("  3. Authentication or permission problems");
        logger.error("  4. Invalid configuration");
        
        if (!ex.getAttemptErrors().isEmpty()) {
            logger.error("📋 Attempt History:");
            for (String error : ex.getAttemptErrors()) {
                logger.error("  • {}", error);
            }
        }
    }
    
    private static void handleValidationException(ValidationException ex) {
        logger.error("Validation Error: {}", ex.getMessage());
        
        logger.error("✅ Data Validation Error:");
        logger.error("{}", ex.getMessage());
        
        if (!ex.getValidationErrors().isEmpty()) {
            logger.error("🔍 Validation Details:");
            for (String error : ex.getValidationErrors()) {
                logger.error("  • {}", error);
            }
        }
    }
    
    private static void handleGenericSyncException(SyncException ex) {
        logger.error("Generic Sync Error: {}", ex.getMessage());
        
        logger.error("❌ Sync Error:");
        logger.error("{}", ex.getMessage());
        logger.error("General troubleshooting:");
        logger.error("  1. Check your configuration");
        logger.error("  2. Verify network connectivity");
        logger.error("  3. Check logs for more details");
        logger.error("  4. Try running with fewer repositories first");
    }
    
    private static void handleGenericException(Throwable ex) {
        logger.error("Unexpected Error: {}", ex.getMessage());
        
        logger.error("❌ Unexpected Error:");
        logger.error("{}", ex.getMessage());
        logger.error("General troubleshooting:");
        logger.error("  1. Check your configuration");
        logger.error("  2. Verify network connectivity");
        logger.error("  3. Check logs for more details");
        logger.error("  4. Try running with fewer repositories first");
    }
    
    /**
     * Quick check if an exception should cause the entire sync to stop
     */
    public static boolean isFatalError(Throwable ex) {
        if (ex instanceof ConfigurationException) {
            return true; // Can't continue without proper config
        }
        
        if (ex instanceof GitHubApiException) {
            GitHubApiException ghe = (GitHubApiException) ex;
            return ghe.isAuthenticationError(); // Bad token = can't continue
        }
        
        if (ex instanceof FirestoreException) {
            // Most Firestore errors are recoverable, but some aren't
            return ex.getMessage().contains("permission") || ex.getMessage().contains("authentication");
        }
        
        return false; // Most other errors are recoverable
    }
    
    /**
     * Suggest retry for recoverable errors
     */
    public static boolean shouldRetry(Throwable ex) {
        if (ex instanceof GitHubApiException) {
            GitHubApiException ghe = (GitHubApiException) ex;
            return ghe.isRateLimited() || ghe.getStatusCode() >= 500;
        }
        
        if (ex instanceof FirestoreException) {
            return !ex.getMessage().contains("permission"); // Retry unless it's permissions
        }
        
        if (ex instanceof AdapterException) {
            return !ex.getMessage().contains("authentication"); // Retry unless auth failed
        }
        
        return ex instanceof java.net.SocketTimeoutException || 
               ex instanceof java.net.ConnectException ||
               ex instanceof java.io.IOException;
    }
}
