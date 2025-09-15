package com.example.model;

import lombok.Data;
import lombok.AllArgsConstructor;
import java.util.Map;

/**
 * Simple health check info for any target system.
 * Tells us if JIRA, Firestore, etc. are working properly.
 */
@Data
@AllArgsConstructor
public class TargetSystemHealth {
    private final boolean healthy;
    private final String message;
    private final Map<String, Object> metrics;
}
