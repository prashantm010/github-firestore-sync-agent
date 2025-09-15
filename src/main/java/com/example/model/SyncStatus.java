package com.example.model;

/**
 * Simple enum to track where we are in the sync process.
 */
public enum SyncStatus {
    IN_PROGRESS,  // Currently working on it
    SUCCESS,      // All good!
    FAILED,       // Something went wrong
    CANCELLED     // User stopped it
}
