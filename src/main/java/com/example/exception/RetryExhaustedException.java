package com.example.exception;

import lombok.Getter;
import java.time.LocalDateTime;
import java.util.List;
import java.util.ArrayList;

/**
 * When we've tried something multiple times and it keeps failing.
 * This gives us details about all the attempts we made.
 */
@Getter
public class RetryExhaustedException extends RuntimeException {
    
    private final int maxAttempts;
    private final int actualAttempts;
    private final String operation;
    private final LocalDateTime firstAttempt;
    private final LocalDateTime lastAttempt;
    private final List<String> attemptErrors;
    
    public RetryExhaustedException(String message, int maxAttempts, int actualAttempts, String operation) {
        super(message);
        this.maxAttempts = maxAttempts;
        this.actualAttempts = actualAttempts;
        this.operation = operation;
        this.firstAttempt = LocalDateTime.now();
        this.lastAttempt = LocalDateTime.now();
        this.attemptErrors = new ArrayList<>();
    }
    
    public RetryExhaustedException(String message, Throwable finalCause, int maxAttempts, int actualAttempts, String operation) {
        super(message, finalCause);
        this.maxAttempts = maxAttempts;
        this.actualAttempts = actualAttempts;
        this.operation = operation;
        this.firstAttempt = LocalDateTime.now();
        this.lastAttempt = LocalDateTime.now();
        this.attemptErrors = new ArrayList<>();
    }
    
    public RetryExhaustedException(String message, Throwable finalCause, int maxAttempts, int actualAttempts, 
                                 String operation, LocalDateTime firstAttempt, LocalDateTime lastAttempt, 
                                 List<String> attemptErrors) {
        super(message, finalCause);
        this.maxAttempts = maxAttempts;
        this.actualAttempts = actualAttempts;
        this.operation = operation;
        this.firstAttempt = firstAttempt;
        this.lastAttempt = lastAttempt;
        this.attemptErrors = attemptErrors != null ? new ArrayList<>(attemptErrors) : new ArrayList<>();
    }
    
    @Override
    public String getMessage() {
        StringBuilder msg = new StringBuilder(super.getMessage());
        
        msg.append("\n\nRetry Details:");
        msg.append("\n  Operation: ").append(operation != null ? operation : "unknown");
        msg.append("\n  Attempts: ").append(actualAttempts).append("/").append(maxAttempts);
        
        if (firstAttempt != null && lastAttempt != null) {
            msg.append("\n  Duration: ").append(firstAttempt).append(" to ").append(lastAttempt);
        }
        
        if (!attemptErrors.isEmpty()) {
            msg.append("\n  Attempt History:");
            for (int i = 0; i < attemptErrors.size(); i++) {
                msg.append("\n    ").append(i + 1).append(". ").append(attemptErrors.get(i));
            }
        }
        
        return msg.toString();
    }
    
    /**
     * How long did we spend retrying?
     */
    public long getTotalRetryDurationMs() {
        if (firstAttempt == null || lastAttempt == null) {
            return 0;
        }
        return java.time.Duration.between(firstAttempt, lastAttempt).toMillis();
    }
    
    /**
     * Builder pattern for creating retry exceptions with detailed history
     */
    public static class Builder {
        private String message;
        private Throwable finalCause;
        private int maxAttempts;
        private int actualAttempts;
        private String operation;
        private LocalDateTime firstAttempt;
        private LocalDateTime lastAttempt;
        private final List<String> attemptErrors = new ArrayList<>();
        
        public Builder message(String message) {
            this.message = message;
            return this;
        }
        
        public Builder finalCause(Throwable cause) {
            this.finalCause = cause;
            return this;
        }
        
        public Builder maxAttempts(int max) {
            this.maxAttempts = max;
            return this;
        }
        
        public Builder actualAttempts(int actual) {
            this.actualAttempts = actual;
            return this;
        }
        
        public Builder operation(String operation) {
            this.operation = operation;
            return this;
        }
        
        public Builder firstAttempt(LocalDateTime time) {
            this.firstAttempt = time;
            return this;
        }
        
        public Builder lastAttempt(LocalDateTime time) {
            this.lastAttempt = time;
            return this;
        }
        
        public Builder addAttemptError(String error) {
            this.attemptErrors.add(error);
            return this;
        }
        
        public Builder addAttemptError(int attemptNumber, Throwable error) {
            this.attemptErrors.add("Attempt " + attemptNumber + ": " + error.getMessage());
            return this;
        }
        
        public RetryExhaustedException build() {
            String finalMessage = message != null ? message : "All retry attempts failed";
            return new RetryExhaustedException(finalMessage, finalCause, maxAttempts, actualAttempts, 
                                              operation, firstAttempt, lastAttempt, attemptErrors);
        }
    }
    
    public static Builder builder() {
        return new Builder();
    }
}
