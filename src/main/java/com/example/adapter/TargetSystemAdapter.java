package com.example.adapter;

import com.example.model.GitHubIssue;
import com.example.model.TargetSystemHealth;
import com.example.exception.AdapterException;

import java.util.List;
import java.util.Map;

/**
 * Interface for target system adapters that can receive synchronized GitHub issues.
 * This enables extending the sync agent to support multiple target systems like JIRA, Trello, etc.
 */
public interface TargetSystemAdapter {
    
    /**
     * Get the name/identifier of this target system.
     */
    String getSystemName();
    
    /**
     * Initialize the adapter with system-specific configuration.
     * 
     * @param configuration System-specific configuration parameters
     * @throws AdapterException if initialization fails
     */
    void initialize(Map<String, Object> configuration) throws AdapterException;
    
    /**
     * Transform a GitHub issue to the target system's format and save it.
     * 
     * @param issue GitHub issue to transform and save
     * @param targetContext Additional context for transformation (e.g., project key, board ID)
     * @return Identifier of the created item in the target system
     * @throws AdapterException if transformation or save operation fails
     */
    String saveIssue(GitHubIssue issue, Map<String, Object> targetContext) throws AdapterException;
    
    /**
     * Transform and save multiple GitHub issues in batch.
     * 
     * @param issues List of GitHub issues to transform and save
     * @param targetContext Additional context for transformation
     * @return Map of GitHub issue IDs to target system identifiers
     * @throws AdapterException if batch operation fails
     */
    Map<Long, String> saveIssuesBatch(List<GitHubIssue> issues, Map<String, Object> targetContext) throws AdapterException;
    
    /**
     * Check if an issue already exists in the target system.
     * 
     * @param githubIssueId GitHub issue ID
     * @param targetContext Additional context for lookup
     * @return true if the issue exists, false otherwise
     */
    boolean issueExists(Long githubIssueId, Map<String, Object> targetContext);
    
    /**
     * Update an existing issue in the target system.
     * 
     * @param issue Updated GitHub issue
     * @param targetSystemId Identifier of the item in the target system
     * @param targetContext Additional context for update
     * @return true if update was successful
     * @throws AdapterException if update operation fails
     */
    boolean updateIssue(GitHubIssue issue, String targetSystemId, Map<String, Object> targetContext) throws AdapterException;
    
    /**
     * Get health/connectivity status of the target system.
     * 
     * @return Health information including connectivity status and any relevant metrics
     */
    TargetSystemHealth getHealth();
    
    /**
     * Clean up resources and close connections.
     */
    void close();
    
}
