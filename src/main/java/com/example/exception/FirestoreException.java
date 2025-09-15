package com.example.exception;

import lombok.Getter;

/**
 * When Firestore gives us trouble - connection issues, permission problems, etc.
 */
@Getter
public class FirestoreException extends RuntimeException {
    
    private final String operation;
    private final String documentId;
    private final String collectionName;
    
    public FirestoreException(String message) {
        super(message);
        this.operation = null;
        this.documentId = null;
        this.collectionName = null;
    }
    
    public FirestoreException(String message, Throwable cause) {
        super(message, cause);
        this.operation = null;
        this.documentId = null;
        this.collectionName = null;
    }
    
    public FirestoreException(String message, String operation) {
        super(message);
        this.operation = operation;
        this.documentId = null;
        this.collectionName = null;
    }
    
    public FirestoreException(String message, String operation, String documentId) {
        super(message);
        this.operation = operation;
        this.documentId = documentId;
        this.collectionName = null;
    }
    
    public FirestoreException(String message, String operation, String documentId, String collectionName) {
        super(message);
        this.operation = operation;
        this.documentId = documentId;
        this.collectionName = collectionName;
    }
    
    public FirestoreException(String message, Throwable cause, String operation) {
        super(message, cause);
        this.operation = operation;
        this.documentId = null;
        this.collectionName = null;
    }
    
    public FirestoreException(String message, Throwable cause, String operation, String documentId) {
        super(message, cause);
        this.operation = operation;
        this.documentId = documentId;
        this.collectionName = null;
    }
    
    @Override
    public String getMessage() {
        StringBuilder msg = new StringBuilder(super.getMessage());
        
        if (operation != null) {
            msg.append(" (Operation: ").append(operation).append(")");
        }
        
        if (collectionName != null) {
            msg.append(" [Collection: ").append(collectionName).append("]");
        }
        
        if (documentId != null) {
            msg.append(" [Document: ").append(documentId).append("]");
        }
        
        return msg.toString();
    }
}
