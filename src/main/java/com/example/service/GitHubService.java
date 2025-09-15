package com.example.service;

import com.example.config.SyncConfiguration;
import com.example.model.GitHubIssue;
import com.example.exception.GitHubApiException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dev.failsafe.Failsafe;
import dev.failsafe.RetryPolicy;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Service for interacting with GitHub REST API to fetch repository issues.
 * Includes retry logic, rate limiting handling, and error management.
 */
public class GitHubService {
    
    private static final Logger logger = LoggerFactory.getLogger(GitHubService.class);
    
    private final SyncConfiguration config;
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final RetryPolicy<Response> retryPolicy;
    
    public GitHubService(SyncConfiguration config) {
        this.config = config;
        this.httpClient = createHttpClient();
        this.objectMapper = createObjectMapper();
        this.retryPolicy = createRetryPolicy();
    }
    
    /**
     * Fetch the most recent issues from a GitHub repository.
     * 
     * @param repositoryFullName Repository in format "owner/repo"
     * @return List of GitHub issues, sorted by creation date (newest first)
     * @throws GitHubApiException if unable to fetch issues
     */
    public List<GitHubIssue> fetchRecentIssues(String repositoryFullName) {
        logger.info("Fetching {} recent issues from repository: {}", 
                config.getMaxIssuesPerSync(), repositoryFullName);
        
        String url = String.format("%s/repos/%s/issues?state=all&sort=created&direction=desc&per_page=%d",
                config.getGithubBaseUrl(), repositoryFullName, config.getMaxIssuesPerSync());
        
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + config.getGithubToken())
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "GitHubFirestoreSync/1.0")
                .build();
        
        try {
            Response response = Failsafe.with(retryPolicy)
                    .get(() -> {
                        Response r = httpClient.newCall(request).execute();
                        if (!r.isSuccessful()) {
                            handleErrorResponse(r, repositoryFullName);
                        }
                        return r;
                    });
            
            String responseBody = response.body().string();
            response.close();
            
            List<GitHubIssue> issues = objectMapper.readValue(responseBody, new TypeReference<List<GitHubIssue>>() {});
            
            // Set repository name for each issue
            issues.forEach(issue -> {
                issue.setRepositoryFullName(repositoryFullName);
                if (issue.getSyncedAt() == null) {
                    issue.setSyncedAt(LocalDateTime.now());
                }
            });
            
            logger.info("Successfully fetched {} issues from {}", issues.size(), repositoryFullName);
            return issues;
            
        } catch (Exception e) {
            throw new GitHubApiException("Failed to fetch issues from repository: " + repositoryFullName, e, repositoryFullName);
        }
    }
    
    /**
     * Check if a specific issue exists in the repository.
     * 
     * @param repositoryFullName Repository in format "owner/repo"
     * @param issueNumber Issue number to check
     * @return GitHubIssue if found, null otherwise
     */
    public GitHubIssue fetchSingleIssue(String repositoryFullName, Long issueNumber) {
        logger.debug("Fetching single issue #{} from repository: {}", issueNumber, repositoryFullName);
        
        String url = String.format("%s/repos/%s/issues/%d", 
                config.getGithubBaseUrl(), repositoryFullName, issueNumber);
        
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + config.getGithubToken())
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "GitHubFirestoreSync/1.0")
                .build();
        
        try {
            Response response = httpClient.newCall(request).execute();
            
            if (response.code() == 404) {
                response.close();
                return null; // Issue not found
            }
            
            if (!response.isSuccessful()) {
                handleErrorResponse(response, repositoryFullName);
            }
            
            String responseBody = response.body().string();
            response.close();
            
            GitHubIssue issue = objectMapper.readValue(responseBody, GitHubIssue.class);
            issue.setRepositoryFullName(repositoryFullName);
            issue.setSyncedAt(LocalDateTime.now());
            
            return issue;
            
        } catch (IOException e) {
            throw new GitHubApiException("Failed to fetch issue #" + issueNumber + 
                    " from repository: " + repositoryFullName, e, repositoryFullName);
        }
    }
    
    private OkHttpClient createHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(config.getRequestTimeoutSeconds(), TimeUnit.SECONDS)
                .readTimeout(config.getRequestTimeoutSeconds(), TimeUnit.SECONDS)
                .writeTimeout(config.getRequestTimeoutSeconds(), TimeUnit.SECONDS)
                .build();
    }
    
    private ObjectMapper createObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        
        // Configure custom deserializer for GitHub's datetime format
        mapper.configOverride(LocalDateTime.class)
                .setFormat(com.fasterxml.jackson.annotation.JsonFormat.Value.forPattern(
                        "yyyy-MM-dd'T'HH:mm:ss'Z'"));
        
        return mapper;
    }
    
    private RetryPolicy<Response> createRetryPolicy() {
        return RetryPolicy.<Response>builder()
                .handle(IOException.class)
                .handleResultIf(response -> response != null && isRetryableStatus(response.code()))
                .withDelay(Duration.ofSeconds(config.getRetryDelaySeconds()))
                .withMaxRetries(config.getMaxRetries())
                .onFailedAttempt(event -> {
                    Throwable lastException = event.getLastException();
                    if (lastException != null) {
                        logger.warn("Retry attempt {} failed: {}", 
                                event.getAttemptCount(), lastException.getMessage());
                    } else if (event.getLastResult() != null) {
                        logger.warn("Retry attempt {} failed with HTTP status: {}", 
                                event.getAttemptCount(), event.getLastResult().code());
                    }
                })
                .build();
    }
    
    private boolean isRetryableStatus(int statusCode) {
        // Retry on server errors, rate limiting, and certain client errors
        return statusCode >= 500 || statusCode == 429 || statusCode == 408;
    }
    
    private void handleErrorResponse(Response response, String repositoryFullName) throws IOException {
        int statusCode = response.code();
        String responseBody = response.body() != null ? response.body().string() : "No response body";
        
        String errorMessage = switch (statusCode) {
            case 401 -> "Unauthorized: Check your GitHub token";
            case 403 -> handleForbiddenError(response, responseBody);
            case 404 -> "Repository not found: " + repositoryFullName;
            case 422 -> "Unprocessable Entity: " + responseBody;
            case 429 -> "Rate limit exceeded";
            default -> "HTTP " + statusCode + ": " + responseBody;
        };
        
        response.close();
        throw new GitHubApiException(errorMessage, statusCode, responseBody, repositoryFullName);
    }
    
    private String handleForbiddenError(Response response, String responseBody) {
        String rateLimitRemaining = response.header("X-RateLimit-Remaining");
        String rateLimitReset = response.header("X-RateLimit-Reset");
        
        if ("0".equals(rateLimitRemaining) && rateLimitReset != null) {
            try {
                long resetTime = Long.parseLong(rateLimitReset);
                LocalDateTime resetDateTime = LocalDateTime.ofEpochSecond(resetTime, 0, 
                        java.time.ZoneOffset.UTC);
                return "Rate limit exceeded. Resets at: " + 
                        resetDateTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            } catch (NumberFormatException e) {
                // Fall through to generic message
            }
        }
        
        return "Forbidden: Check repository access permissions or rate limits. " + responseBody;
    }
    
    public void close() {
        if (httpClient != null) {
            httpClient.dispatcher().executorService().shutdown();
            httpClient.connectionPool().evictAll();
        }
    }
    
}
