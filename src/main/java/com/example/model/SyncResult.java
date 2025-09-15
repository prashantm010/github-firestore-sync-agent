package com.example.model;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * Tracks what happened during a sync operation for one repository.
 * Contains all the stats and timing info we need.
 */
@Data
public class SyncResult {
    private final String repositoryFullName;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private SyncStatus status;
    private int issuesFetched;
    private int issuesSaved;
    private int duplicatesSkipped;
    private String errorMessage;
    
    public SyncResult(String repositoryFullName) {
        this.repositoryFullName = repositoryFullName;
        this.status = SyncStatus.IN_PROGRESS;
    }
    
    /**
     * How long did this sync take?
     */
    public long getDurationMs() {
        if (startTime == null || endTime == null) {
            return 0;
        }
        return java.time.Duration.between(startTime, endTime).toMillis();
    }
}
