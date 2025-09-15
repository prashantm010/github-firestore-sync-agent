package com.example.adapter;

import com.example.model.GitHubIssue;
import com.example.model.TargetSystemHealth;
import com.example.exception.AdapterException;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * JIRA implementation of the TargetSystemAdapter interface.
 * This adapter transforms GitHub issues into JIRA issues and manages them via JIRA REST API.
 * 
 * Required configuration:
 * - jiraBaseUrl: JIRA instance URL (e.g., https://company.atlassian.net)
 * - jiraUsername: JIRA username or email
 * - jiraApiToken: JIRA API token
 * - defaultProjectKey: Default JIRA project key for creating issues
 * - defaultIssueType: Default JIRA issue type (e.g., "Task", "Bug")
 */
public class JiraAdapter implements TargetSystemAdapter {
    
    private static final Logger logger = LoggerFactory.getLogger(JiraAdapter.class);
    
    private String jiraBaseUrl;
    private String jiraUsername;
    private String jiraApiToken;
    private String defaultProjectKey;
    private String defaultIssueType;
    
    private OkHttpClient httpClient;
    private ObjectMapper objectMapper;
    private String authHeader;
    
    @Override
    public String getSystemName() {
        return "JIRA";
    }
    
    @Override
    public void initialize(Map<String, Object> configuration) throws AdapterException {
        try {
            // Extract required configuration
            this.jiraBaseUrl = getRequiredConfig(configuration, "jiraBaseUrl");
            this.jiraUsername = getRequiredConfig(configuration, "jiraUsername");
            this.jiraApiToken = getRequiredConfig(configuration, "jiraApiToken");
            this.defaultProjectKey = getRequiredConfig(configuration, "defaultProjectKey");
            this.defaultIssueType = (String) configuration.getOrDefault("defaultIssueType", "Task");
            
            // Remove trailing slash from base URL
            if (this.jiraBaseUrl.endsWith("/")) {
                this.jiraBaseUrl = this.jiraBaseUrl.substring(0, this.jiraBaseUrl.length() - 1);
            }
            
            // Initialize HTTP client
            this.httpClient = new OkHttpClient.Builder()
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .build();
            
            this.objectMapper = new ObjectMapper();
            
            // Create authentication header
            String credentials = jiraUsername + ":" + jiraApiToken;
            this.authHeader = "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes());
            
            logger.info("JiraAdapter initialized for instance: {}", jiraBaseUrl);
            
        } catch (Exception e) {
            throw new AdapterException("Failed to initialize JiraAdapter", e);
        }
    }
    
    @Override
    public String saveIssue(GitHubIssue issue, Map<String, Object> targetContext) throws AdapterException {
        try {
            String projectKey = (String) targetContext.getOrDefault("projectKey", defaultProjectKey);
            String issueType = (String) targetContext.getOrDefault("issueType", defaultIssueType);
            
            // Check if issue already exists
            String existingIssueKey = findExistingIssue(issue.getId(), projectKey);
            if (existingIssueKey != null) {
                logger.debug("JIRA issue already exists for GitHub issue #{}: {}", issue.getId(), existingIssueKey);
                return existingIssueKey;
            }
            
            // Create new JIRA issue
            Map<String, Object> jiraIssue = transformToJiraIssue(issue, projectKey, issueType);
            String issueKey = createJiraIssue(jiraIssue);
            
            logger.info("Created JIRA issue {} for GitHub issue #{}", issueKey, issue.getId());
            return issueKey;
            
        } catch (Exception e) {
            throw new AdapterException("Failed to save GitHub issue #" + issue.getId() + " to JIRA", e);
        }
    }
    
    @Override
    public Map<Long, String> saveIssuesBatch(List<GitHubIssue> issues, Map<String, Object> targetContext) throws AdapterException {
        Map<Long, String> results = new HashMap<>();
        
        // JIRA doesn't have a native batch create API, so we'll process individually
        // For production use, consider implementing bulk operations with proper error handling
        for (GitHubIssue issue : issues) {
            try {
                String jiraIssueKey = saveIssue(issue, targetContext);
                if (jiraIssueKey != null) {
                    results.put(issue.getId(), jiraIssueKey);
                }
            } catch (AdapterException e) {
                logger.error("Failed to save GitHub issue #{} to JIRA", issue.getId(), e);
                // Continue processing other issues
            }
        }
        
        logger.info("Successfully created {} JIRA issues out of {} GitHub issues", 
                results.size(), issues.size());
        return results;
    }
    
    @Override
    public boolean issueExists(Long githubIssueId, Map<String, Object> targetContext) {
        try {
            String projectKey = (String) targetContext.getOrDefault("projectKey", defaultProjectKey);
            String existingIssueKey = findExistingIssue(githubIssueId, projectKey);
            return existingIssueKey != null;
        } catch (Exception e) {
            logger.warn("Failed to check if GitHub issue #{} exists in JIRA", githubIssueId, e);
            return false;
        }
    }
    
    @Override
    public boolean updateIssue(GitHubIssue issue, String targetSystemId, Map<String, Object> targetContext) throws AdapterException {
        try {
            // Update JIRA issue with latest GitHub issue data
            Map<String, Object> updateFields = createUpdateFields(issue);
            
            String url = jiraBaseUrl + "/rest/api/3/issue/" + targetSystemId;
            
            RequestBody body = RequestBody.create(
                    objectMapper.writeValueAsString(Map.of("fields", updateFields)),
                    MediaType.get("application/json"));
            
            Request request = new Request.Builder()
                    .url(url)
                    .put(body)
                    .header("Authorization", authHeader)
                    .header("Content-Type", "application/json")
                    .build();
            
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful()) {
                    logger.info("Updated JIRA issue {} for GitHub issue #{}", targetSystemId, issue.getId());
                    return true;
                } else {
                    String responseBody = response.body() != null ? response.body().string() : "";
                    throw new AdapterException("Failed to update JIRA issue " + targetSystemId + 
                            ": HTTP " + response.code() + " - " + responseBody);
                }
            }
            
        } catch (Exception e) {
            throw new AdapterException("Failed to update JIRA issue: " + targetSystemId, e);
        }
    }
    
    @Override
    public TargetSystemHealth getHealth() {
        try {
            // Test JIRA connectivity by getting server info
            String url = jiraBaseUrl + "/rest/api/3/serverInfo";
            
            Request request = new Request.Builder()
                    .url(url)
                    .header("Authorization", authHeader)
                    .build();
            
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful()) {
                    String responseBody = response.body().string();
                    Map<String, Object> serverInfo = objectMapper.readValue(responseBody, Map.class);
                    
                    Map<String, Object> metrics = new HashMap<>();
                    metrics.put("jiraBaseUrl", jiraBaseUrl);
                    metrics.put("serverVersion", serverInfo.get("version"));
                    metrics.put("responseTime", "OK");
                    
                    return new TargetSystemHealth(true, "JIRA is healthy", metrics);
                } else {
                    return new TargetSystemHealth(false, "JIRA health check failed: HTTP " + response.code(), 
                            Map.of("httpStatus", response.code()));
                }
            }
            
        } catch (Exception e) {
            logger.error("JIRA health check failed", e);
            return new TargetSystemHealth(false, "JIRA health check failed: " + e.getMessage(), 
                    Map.of("error", e.getMessage()));
        }
    }
    
    @Override
    public void close() {
        if (httpClient != null) {
            httpClient.dispatcher().executorService().shutdown();
            httpClient.connectionPool().evictAll();
        }
    }
    
    private String getRequiredConfig(Map<String, Object> config, String key) throws AdapterException {
        Object value = config.get(key);
        if (value == null || value.toString().trim().isEmpty()) {
            throw new AdapterException("Required configuration missing: " + key);
        }
        return value.toString().trim();
    }
    
    private Map<String, Object> transformToJiraIssue(GitHubIssue githubIssue, String projectKey, String issueType) {
        Map<String, Object> fields = new HashMap<>();
        
        // Basic required fields
        fields.put("project", Map.of("key", projectKey));
        fields.put("issuetype", Map.of("name", issueType));
        fields.put("summary", "[GitHub #" + githubIssue.getId() + "] " + githubIssue.getTitle());
        
        // Description with GitHub context
        StringBuilder description = new StringBuilder();
        description.append("*Imported from GitHub Issue #").append(githubIssue.getId()).append("*\n\n");
        description.append("*Repository:* ").append(githubIssue.getRepositoryFullName()).append("\n");
        description.append("*GitHub URL:* ").append(githubIssue.getHtmlUrl()).append("\n");
        description.append("*Created:* ").append(githubIssue.getCreatedAt()).append("\n");
        description.append("*Status:* ").append(githubIssue.getState()).append("\n\n");
        description.append("*Title:* ").append(githubIssue.getTitle());
        
        fields.put("description", Map.of(
                "type", "doc",
                "version", 1,
                "content", List.of(Map.of(
                        "type", "paragraph",
                        "content", List.of(Map.of(
                                "type", "text",
                                "text", description.toString()
                        ))
                ))
        ));
        
        // Custom field for GitHub issue ID (if configured)
        // This would need to be configured based on your JIRA instance
        // fields.put("customfield_10001", githubIssue.getId().toString());
        
        return Map.of("fields", fields);
    }
    
    private Map<String, Object> createUpdateFields(GitHubIssue githubIssue) {
        Map<String, Object> fields = new HashMap<>();
        
        // Update summary
        fields.put("summary", "[GitHub #" + githubIssue.getId() + "] " + githubIssue.getTitle());
        
        // Update description (similar to creation)
        StringBuilder description = new StringBuilder();
        description.append("*Updated from GitHub Issue #").append(githubIssue.getId()).append("*\n\n");
        description.append("*Repository:* ").append(githubIssue.getRepositoryFullName()).append("\n");
        description.append("*GitHub URL:* ").append(githubIssue.getHtmlUrl()).append("\n");
        description.append("*Status:* ").append(githubIssue.getState()).append("\n");
        description.append("*Last Synced:* ").append(githubIssue.getSyncedAt()).append("\n\n");
        description.append("*Title:* ").append(githubIssue.getTitle());
        
        fields.put("description", Map.of(
                "type", "doc",
                "version", 1,
                "content", List.of(Map.of(
                        "type", "paragraph",
                        "content", List.of(Map.of(
                                "type", "text",
                                "text", description.toString()
                        ))
                ))
        ));
        
        return fields;
    }
    
    private String findExistingIssue(Long githubIssueId, String projectKey) throws IOException {
        // Search for existing JIRA issue using JQL
        // This searches for issues with the GitHub issue ID in the summary
        String jql = "project = " + projectKey + " AND summary ~ \"[GitHub #" + githubIssueId + "]\"";
        
        String url = jiraBaseUrl + "/rest/api/3/search?jql=" + 
                java.net.URLEncoder.encode(jql, "UTF-8") + "&fields=key";
        
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", authHeader)
                .build();
        
        try (Response response = httpClient.newCall(request).execute()) {
            if (response.isSuccessful()) {
                String responseBody = response.body().string();
                Map<String, Object> searchResult = objectMapper.readValue(responseBody, Map.class);
                
                List<Map<String, Object>> issues = (List<Map<String, Object>>) searchResult.get("issues");
                if (issues != null && !issues.isEmpty()) {
                    return (String) issues.get(0).get("key");
                }
            }
            return null;
        }
    }
    
    private String createJiraIssue(Map<String, Object> jiraIssue) throws IOException, AdapterException {
        String url = jiraBaseUrl + "/rest/api/3/issue";
        
        RequestBody body = RequestBody.create(
                objectMapper.writeValueAsString(jiraIssue),
                MediaType.get("application/json"));
        
        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .header("Authorization", authHeader)
                .header("Content-Type", "application/json")
                .build();
        
        try (Response response = httpClient.newCall(request).execute()) {
            if (response.isSuccessful()) {
                String responseBody = response.body().string();
                Map<String, Object> result = objectMapper.readValue(responseBody, Map.class);
                return (String) result.get("key");
            } else {
                String responseBody = response.body() != null ? response.body().string() : "";
                throw new AdapterException("Failed to create JIRA issue: HTTP " + response.code() + " - " + responseBody);
            }
        }
    }
}
