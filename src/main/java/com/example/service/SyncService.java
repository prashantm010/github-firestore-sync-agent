package com.example.service;

import com.example.config.SyncConfiguration;
import com.example.model.GitHubIssue;
import com.example.model.SyncResult;
import com.example.model.SyncStatus;
import com.example.model.SyncHealthInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Closeable;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Main orchestration service that coordinates the synchronization process
 * between GitHub and Firestore. Handles the complete sync workflow.
 */
public class SyncService implements Closeable {
    
    private static final Logger logger = LoggerFactory.getLogger(SyncService.class);
    
    private final SyncConfiguration config;
    private final GitHubService gitHubService;
    private final FirestoreService firestoreService;
    
    public SyncService(SyncConfiguration config) throws Exception {
        this.config = config;
        this.gitHubService = new GitHubService(config);
        this.firestoreService = new FirestoreService(config);
        
        logger.info("SyncService initialized with configuration for project: {}", 
                config.getFirestoreProjectId());
    }
    
    /**
     * Perform a complete synchronization for a single repository.
     * 
     * @param repositoryFullName Repository in format "owner/repo"
     * @return SyncResult containing statistics about the sync operation
     */
    public SyncResult syncRepository(String repositoryFullName) {
        logger.info("Starting sync for repository: {}", repositoryFullName);
        
        SyncResult result = new SyncResult(repositoryFullName);
        result.setStartTime(LocalDateTime.now());
        
        try {
            // Step 1: Fetch recent issues from GitHub
            logger.info("Fetching {} recent issues from GitHub", config.getMaxIssuesPerSync());
            List<GitHubIssue> githubIssues = gitHubService.fetchRecentIssues(repositoryFullName);
            result.setIssuesFetched(githubIssues.size());
            
            if (githubIssues.isEmpty()) {
                logger.info("No issues found for repository: {}", repositoryFullName);
                result.setStatus(SyncStatus.SUCCESS);
                result.setEndTime(LocalDateTime.now());
                return result;
            }
            
            // Step 2: Save issues to Firestore (with duplicate prevention)
            logger.info("Saving {} issues to Firestore", githubIssues.size());
            int savedCount = firestoreService.saveManyIssues(githubIssues);
            result.setIssuesSaved(savedCount);
            result.setDuplicatesSkipped(githubIssues.size() - savedCount);
            
            // Step 3: Log final results
            result.setStatus(SyncStatus.SUCCESS);
            result.setEndTime(LocalDateTime.now());
            
            logger.info("Sync completed for repository: {}. Fetched: {}, Saved: {}, Skipped duplicates: {}, Duration: {}ms",
                    repositoryFullName, 
                    result.getIssuesFetched(),
                    result.getIssuesSaved(),
                    result.getDuplicatesSkipped(),
                    result.getDurationMs());
            
            return result;
            
        } catch (Exception e) {
            logger.error("Sync failed for repository: {}", repositoryFullName, e);
            result.setStatus(SyncStatus.FAILED);
            result.setErrorMessage(e.getMessage());
            result.setEndTime(LocalDateTime.now());
            return result;
        }
    }
    
    /**
     * Perform synchronization for multiple repositories.
     */
    public List<SyncResult> syncRepositories(List<String> repositoryFullNames) {
        logger.info("Starting batch sync for {} repositories", repositoryFullNames.size());
        
        return repositoryFullNames.stream()
                .map(this::syncRepository)
                .toList();
    }
    
    /**
     * Verify a single issue exists in both GitHub and Firestore.
     */
    public boolean verifyIssueSync(String repositoryFullName, Long issueId) {
        try {
            // Check GitHub
            GitHubIssue githubIssue = gitHubService.fetchSingleIssue(repositoryFullName, issueId);
            if (githubIssue == null) {
                logger.warn("Issue #{} not found in GitHub repository: {}", issueId, repositoryFullName);
                return false;
            }
            
            // Check Firestore
            var firestoreIssue = firestoreService.getIssue(repositoryFullName, issueId);
            if (firestoreIssue.isEmpty()) {
                logger.warn("Issue #{} not found in Firestore for repository: {}", issueId, repositoryFullName);
                return false;
            }
            
            logger.info("Issue #{} verified in both GitHub and Firestore", issueId);
            return true;
            
        } catch (Exception e) {
            logger.error("Failed to verify issue #{} for repository: {}", issueId, repositoryFullName, e);
            return false;
        }
    }
    
    /**
     * Get synchronization statistics and health check information.
     */
    public SyncHealthInfo getHealthInfo() {
        try {
            Map<String, Object> firestoreStats = firestoreService.getCollectionStats();
            
            return new SyncHealthInfo(
                    true,
                    "Sync service is healthy",
                    LocalDateTime.now(),
                    firestoreStats
            );
            
        } catch (Exception e) {
            logger.error("Health check failed", e);
            return new SyncHealthInfo(
                    false,
                    "Health check failed: " + e.getMessage(),
                    LocalDateTime.now(),
                    Map.of("error", e.getMessage())
            );
        }
    }
    
    @Override
    public void close() {
        logger.info("Closing SyncService");
        
        if (gitHubService != null) {
            gitHubService.close();
        }
        
        if (firestoreService != null) {
            firestoreService.close();
        }
    }
    
}
