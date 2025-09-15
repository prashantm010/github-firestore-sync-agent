package com.example.model;

import lombok.Data;
import lombok.AllArgsConstructor;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Tells us if everything is working properly.
 * Like a health check for our sync system.
 */
@Data
@AllArgsConstructor
public class SyncHealthInfo {
    private final boolean healthy;
    private final String message;
    private final LocalDateTime timestamp;
    private final Map<String, Object> details;
}
