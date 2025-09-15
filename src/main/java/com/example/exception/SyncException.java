package com.example.exception;

/**
 * The main exception that covers all sync-related problems.
 * Think of this as the parent for all our custom exceptions.
 */
public class SyncException extends Exception {
    
    public SyncException(String message) {
        super(message);
    }
    
    public SyncException(String message, Throwable cause) {
        super(message, cause);
    }
    
    public SyncException(Throwable cause) {
        super(cause);
    }
}
