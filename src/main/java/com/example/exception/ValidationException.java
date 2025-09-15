package com.example.exception;

import lombok.Getter;
import java.util.List;
import java.util.ArrayList;

/**
 * When data doesn't look right - invalid repo names, malformed URLs, etc.
 * Helps catch problems before we waste time trying to sync bad data.
 */
@Getter
public class ValidationException extends RuntimeException {
    
    private final String fieldName;
    private final Object fieldValue;
    private final List<String> validationErrors;
    
    public ValidationException(String message) {
        super(message);
        this.fieldName = null;
        this.fieldValue = null;
        this.validationErrors = new ArrayList<>();
    }
    
    public ValidationException(String message, String fieldName, Object fieldValue) {
        super(message);
        this.fieldName = fieldName;
        this.fieldValue = fieldValue;
        this.validationErrors = new ArrayList<>();
    }
    
    public ValidationException(String message, List<String> validationErrors) {
        super(message);
        this.fieldName = null;
        this.fieldValue = null;
        this.validationErrors = validationErrors != null ? new ArrayList<>(validationErrors) : new ArrayList<>();
    }
    
    public ValidationException(String message, String fieldName, Object fieldValue, List<String> validationErrors) {
        super(message);
        this.fieldName = fieldName;
        this.fieldValue = fieldValue;
        this.validationErrors = validationErrors != null ? new ArrayList<>(validationErrors) : new ArrayList<>();
    }
    
    /**
     * Add another validation error to the list
     */
    public ValidationException addError(String error) {
        this.validationErrors.add(error);
        return this;
    }
    
    @Override
    public String getMessage() {
        StringBuilder msg = new StringBuilder(super.getMessage());
        
        if (fieldName != null) {
            msg.append(" (Field: ").append(fieldName);
            if (fieldValue != null) {
                msg.append(" = ").append(fieldValue);
            }
            msg.append(")");
        }
        
        if (!validationErrors.isEmpty()) {
            msg.append("\n\nValidation Errors:");
            for (int i = 0; i < validationErrors.size(); i++) {
                msg.append("\n  ").append(i + 1).append(". ").append(validationErrors.get(i));
            }
        }
        
        return msg.toString();
    }
    
    /**
     * Factory methods for common validation problems
     */
    public static ValidationException invalidRepositoryName(String repoName) {
        return new ValidationException(
            "Invalid repository name format",
            "repositoryFullName",
            repoName
        ).addError("Repository name must be in format 'owner/repo'")
         .addError("Example: 'microsoft/typescript' or 'facebook/react'")
         .addError("Only letters, numbers, dots, dashes, and underscores allowed");
    }
    
    public static ValidationException invalidUrl(String fieldName, String url) {
        return new ValidationException(
            "Invalid URL format",
            fieldName,
            url
        ).addError("URL must start with http:// or https://")
         .addError("Example: https://api.github.com");
    }
    
    public static ValidationException emptyField(String fieldName) {
        return new ValidationException(
            "Required field is empty",
            fieldName,
            null
        ).addError("This field cannot be null or empty");
    }
    
    public static ValidationException invalidRange(String fieldName, Object value, Object min, Object max) {
        return new ValidationException(
            "Value is outside valid range",
            fieldName,
            value
        ).addError("Value must be between " + min + " and " + max);
    }
    
    public static ValidationException invalidChoice(String fieldName, Object value, List<Object> validChoices) {
        ValidationException ex = new ValidationException(
            "Invalid choice",
            fieldName,
            value
        );
        
        if (validChoices != null && !validChoices.isEmpty()) {
            StringBuilder choices = new StringBuilder("Valid choices: ");
            for (int i = 0; i < validChoices.size(); i++) {
                if (i > 0) choices.append(", ");
                choices.append(validChoices.get(i));
            }
            ex.addError(choices.toString());
        }
        
        return ex;
    }
    
    /**
     * Builder for creating complex validation exceptions
     */
    public static class Builder {
        private String message = "Validation failed";
        private String fieldName;
        private Object fieldValue;
        private final List<String> errors = new ArrayList<>();
        
        public Builder message(String message) {
            this.message = message;
            return this;
        }
        
        public Builder field(String name, Object value) {
            this.fieldName = name;
            this.fieldValue = value;
            return this;
        }
        
        public Builder addError(String error) {
            this.errors.add(error);
            return this;
        }
        
        public ValidationException build() {
            return new ValidationException(message, fieldName, fieldValue, errors);
        }
    }
    
    public static Builder builder() {
        return new Builder();
    }
}
