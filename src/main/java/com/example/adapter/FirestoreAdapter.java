package com.example.adapter;

import com.example.model.GitHubIssue;
import com.example.model.TargetSystemHealth;
import com.example.exception.AdapterException;
import com.example.service.FirestoreService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Firestore implementation of the TargetSystemAdapter interface.
 * This wraps the existing FirestoreService to conform to the adapter pattern.
 */
public class FirestoreAdapter implements TargetSystemAdapter {
    
    private static final Logger logger = LoggerFactory.getLogger(FirestoreAdapter.class);
    
    private FirestoreService firestoreService;
    
    @Override
    public String getSystemName() {
        return "Firestore";
    }
    
    @Override
    public void initialize(Map<String, Object> configuration) throws AdapterException {
        try {
            // FirestoreService is initialized externally and passed via configuration
            this.firestoreService = (FirestoreService) configuration.get("firestoreService");
            if (this.firestoreService == null) {
                throw new AdapterException("FirestoreService not provided in configuration");
            }
            logger.info("FirestoreAdapter initialized successfully");
        } catch (Exception e) {
            throw new AdapterException("Failed to initialize FirestoreAdapter", e);
        }
    }
    
    @Override
    public String saveIssue(GitHubIssue issue, Map<String, Object> targetContext) throws AdapterException {
        try {
            boolean saved = firestoreService.saveIssue(issue);
            if (saved) {
                return issue.getDocumentId();
            } else {
                // Issue was a duplicate
                return null;
            }
        } catch (Exception e) {
            throw new AdapterException("Failed to save issue to Firestore: " + issue.getId(), e);
        }
    }
    
    @Override
    public Map<Long, String> saveIssuesBatch(List<GitHubIssue> issues, Map<String, Object> targetContext) throws AdapterException {
        try {
            Map<Long, String> result = new HashMap<>();
            
            // Use the existing batch save method
            int savedCount = firestoreService.saveManyIssues(issues);
            logger.info("Saved {} out of {} issues to Firestore", savedCount, issues.size());
            
            // For Firestore, we'll map each issue to its document ID
            // Note: This is a simplified mapping since the batch method doesn't return individual results
            for (GitHubIssue issue : issues) {
                result.put(issue.getId(), issue.getDocumentId());
            }
            
            return result;
        } catch (Exception e) {
            throw new AdapterException("Failed to save issues batch to Firestore", e);
        }
    }
    
    @Override
    public boolean issueExists(Long githubIssueId, Map<String, Object> targetContext) {
        try {
            String repositoryFullName = (String) targetContext.get("repositoryFullName");
            if (repositoryFullName == null) {
                throw new IllegalArgumentException("repositoryFullName required in targetContext");
            }
            
            return firestoreService.getIssue(repositoryFullName, githubIssueId).isPresent();
        } catch (Exception e) {
            logger.warn("Failed to check if issue exists in Firestore: {}", githubIssueId, e);
            return false;
        }
    }
    
    @Override
    public boolean updateIssue(GitHubIssue issue, String targetSystemId, Map<String, Object> targetContext) throws AdapterException {
        try {
            // For Firestore, update is the same as save (upsert operation)
            return firestoreService.saveIssue(issue);
        } catch (Exception e) {
            throw new AdapterException("Failed to update issue in Firestore: " + targetSystemId, e);
        }
    }
    
    @Override
    public TargetSystemHealth getHealth() {
        try {
            Map<String, Object> stats = firestoreService.getCollectionStats();
            return new TargetSystemHealth(true, "Firestore is healthy", stats);
        } catch (Exception e) {
            logger.error("Firestore health check failed", e);
            return new TargetSystemHealth(false, "Firestore health check failed: " + e.getMessage(), 
                    Map.of("error", e.getMessage()));
        }
    }
    
    @Override
    public void close() {
        if (firestoreService != null) {
            firestoreService.close();
        }
    }
}
