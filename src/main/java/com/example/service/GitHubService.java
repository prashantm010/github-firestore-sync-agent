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
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service for interacting with GitHub REST API to fetch repository issues.
 * Includes retry logic, rate limiting handling, and error management.
 */
public class GitHubService {
    
    private static final Logger logger = LoggerFactory.getLogger(GitHubService.class);
    private static final int MAX_RATE_LIMIT_WAIT_SECONDS = 300; // 5 minutes
    private static final int MIN_RATE_LIMIT_REMAINING_THRESHOLD = 10; // Log warning when below this
    private static final int DEFAULT_PER_PAGE = 100; // GitHub's max per page
    private static final int MAX_PAGES_TO_FETCH = 10; // Safety limit for pagination
    private static final Pattern LINK_PATTERN = Pattern.compile("<([^>]+)>;\\s*rel=\"([^\"]+)\"");
    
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
     * This method fetches only the first page up to maxIssuesPerSync limit.
     * 
     * @param repositoryFullName Repository in format "owner/repo"
     * @return List of GitHub issues, sorted by creation date (newest first)
     * @throws GitHubApiException if unable to fetch issues
     */
    public List<GitHubIssue> fetchRecentIssues(String repositoryFullName) {
        logger.info("Fetching {} recent issues from repository: {}",
                config.getMaxIssuesPerSync(), repositoryFullName);
        
        int perPage = Math.min(config.getMaxIssuesPerSync(), DEFAULT_PER_PAGE);
        String url = String.format("%s/repos/%s/issues?state=all&sort=created&direction=desc&per_page=%d&page=1",
                config.getGithubBaseUrl(), repositoryFullName, perPage);
        
        List<GitHubIssue> issues = fetchIssuesFromUrl(url, repositoryFullName);
        
        // Trim to exact limit if needed
        if (issues.size() > config.getMaxIssuesPerSync()) {
            issues = issues.subList(0, config.getMaxIssuesPerSync());
        }
        
        logger.info("Successfully fetched {} issues from {}", issues.size(), repositoryFullName);
        return issues;
    }
    
    /**
     * Fetch all issues from a GitHub repository with pagination support.
     * Fetches all pages up to MAX_PAGES_TO_FETCH limit.
     * 
     * @param repositoryFullName Repository in format "owner/repo"
     * @param maxPages Maximum number of pages to fetch (0 for all pages up to MAX_PAGES_TO_FETCH)
     * @return List of all GitHub issues across all fetched pages
     * @throws GitHubApiException if unable to fetch issues
     */
    public List<GitHubIssue> fetchAllIssuesWithPagination(String repositoryFullName, int maxPages) {
        logger.info("Fetching all issues with pagination from repository: {} (max pages: {})",
                repositoryFullName, maxPages > 0 ? maxPages : "unlimited");
        
        List<GitHubIssue> allIssues = new ArrayList<>();
        String nextUrl = String.format("%s/repos/%s/issues?state=all&sort=created&direction=desc&per_page=%d&page=1",
                config.getGithubBaseUrl(), repositoryFullName, DEFAULT_PER_PAGE);
        
        int pageCount = 0;
        int effectiveMaxPages = maxPages > 0 ? Math.min(maxPages, MAX_PAGES_TO_FETCH) : MAX_PAGES_TO_FETCH;
        
        while (nextUrl != null && pageCount < effectiveMaxPages) {
            pageCount++;
            logger.debug("Fetching page {} from: {}", pageCount, nextUrl);
            
            PaginatedResponse response = fetchIssuesWithPagination(nextUrl, repositoryFullName);
            allIssues.addAll(response.issues);
            nextUrl = response.nextUrl;
            
            logger.info("Fetched page {}: {} issues (total so far: {})", 
                    pageCount, response.issues.size(), allIssues.size());
            
            if (response.issues.isEmpty()) {
                logger.debug("Empty page received, stopping pagination");
                break;
            }
        }
        
        if (nextUrl != null && pageCount >= effectiveMaxPages) {
            logger.warn("Reached maximum page limit of {}. More issues may be available.", effectiveMaxPages);
        }
        
        logger.info("Successfully fetched {} total issues across {} pages from {}", 
                allIssues.size(), pageCount, repositoryFullName);
        return allIssues;
    }
    
    /**
     * Fetch issues from a specific URL (used internally for pagination).
     */
    private List<GitHubIssue> fetchIssuesFromUrl(String url, String repositoryFullName) {
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + config.getGithubToken())
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "GitHubFirestoreSync/1.0")
                .build();
        
        try {
            Response response = Failsafe.with(retryPolicy)
                    .get(() -> executeRequestWithRateLimitHandling(request, repositoryFullName));
            
            String responseBody = response.body().string();
            response.close();
            
            List<GitHubIssue> issues = objectMapper.readValue(responseBody, new TypeReference<List<GitHubIssue>>() {});
            
            // Set repository name and sync time for each issue
            issues.forEach(issue -> {
                issue.setRepositoryFullName(repositoryFullName);
                if (issue.getSyncedAt() == null) {
                    issue.setSyncedAt(LocalDateTime.now());
                }
            });
            
            return issues;
            
        } catch (Exception e) {
            throw new GitHubApiException("Failed to fetch issues from repository: " + repositoryFullName, e, repositoryFullName);
        }
    }
    
    /**
     * Fetch issues with pagination metadata (next URL from Link header).
     */
    private PaginatedResponse fetchIssuesWithPagination(String url, String repositoryFullName) {
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + config.getGithubToken())
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "GitHubFirestoreSync/1.0")
                .build();
        
        try {
            Response response = Failsafe.with(retryPolicy)
                    .get(() -> executeRequestWithRateLimitHandling(request, repositoryFullName));
            
            String responseBody = response.body().string();
            String linkHeader = response.header("Link");
            response.close();
            
            List<GitHubIssue> issues = objectMapper.readValue(responseBody, new TypeReference<List<GitHubIssue>>() {});
            
            // Set repository name and sync time for each issue
            issues.forEach(issue -> {
                issue.setRepositoryFullName(repositoryFullName);
                if (issue.getSyncedAt() == null) {
                    issue.setSyncedAt(LocalDateTime.now());
                }
            });
            
            String nextUrl = parseNextUrl(linkHeader);
            return new PaginatedResponse(issues, nextUrl);
            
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
            Response response = Failsafe.with(retryPolicy)
                    .get(() -> {
                        Response r = executeRequestWithRateLimitHandling(request, repositoryFullName);
                        // Don't retry on 404 - issue simply doesn't exist
                        if (r.code() == 404) {
                            return r;
                        }
                        return r;
                    });
            
            if (response.code() == 404) {
                response.close();
                return null; // Issue not found
            }
            
            String responseBody = response.body().string();
            response.close();
            
            GitHubIssue issue = objectMapper.readValue(responseBody, GitHubIssue.class);
            issue.setRepositoryFullName(repositoryFullName);
            issue.setSyncedAt(LocalDateTime.now());
            
            return issue;
            
        } catch (Exception e) {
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
                // Dynamic delay based on rate limit headers or exponential backoff
                .withDelayFn(ctx -> {
                    Response lastResponse = ctx.getLastResult();
                    
                    // If rate limited, use GitHub's reset time
                    if (lastResponse != null && lastResponse.code() == 429) {
                        Duration rateLimitDelay = calculateRateLimitDelay(lastResponse);
                        if (rateLimitDelay != null) {
                            logger.info("Using rate limit delay: {} seconds", rateLimitDelay.getSeconds());
                            return rateLimitDelay;
                        }
                    }
                    
                    // Otherwise use exponential backoff
                    long delaySeconds = (long) (config.getRetryDelaySeconds() * Math.pow(2, ctx.getAttemptCount() - 1));
                    delaySeconds = Math.min(delaySeconds, 60); // Cap at 60 seconds
                    
                    // Add jitter (±25%)
                    long jitterMs = (long) (Math.random() * 500);
                    return Duration.ofSeconds(delaySeconds).plusMillis(jitterMs);
                })
                .withMaxRetries(config.getMaxRetries())
                .onRetry(event -> {
                    Throwable lastException = event.getLastException();
                    if (lastException != null) {
                        logger.warn("Retry attempt {} of {} failed due to: {}", 
                                event.getAttemptCount(), 
                                config.getMaxRetries(),
                                lastException.getMessage());
                    } else if (event.getLastResult() != null) {
                        Response response = event.getLastResult();
                        int statusCode = response.code();
                        if (statusCode == 429) {
                            String resetTime = response.header("X-RateLimit-Reset");
                            logger.warn("Rate limit exceeded (attempt {}/{}). Reset time: {}", 
                                    event.getAttemptCount(), 
                                    config.getMaxRetries(),
                                    resetTime != null ? formatResetTime(resetTime) : "unknown");
                        } else {
                            logger.warn("Retry attempt {} of {} failed with HTTP status: {}", 
                                    event.getAttemptCount(), 
                                    config.getMaxRetries(),
                                    statusCode);
                        }
                    }
                })
                .onSuccess(event -> {
                    if (event.getAttemptCount() > 1) {
                        logger.info("Request succeeded after {} attempts", event.getAttemptCount());
                    }
                })
                .build();
    }
    
    private boolean isRetryableStatus(int statusCode) {
        // Retry on server errors, rate limiting, and certain client errors
        return statusCode >= 500 || statusCode == 429 || statusCode == 408;
    }
    
    /**
     * Execute HTTP request and check response status.
     * Rate limiting is handled by the Failsafe retry policy.
     */
    private Response executeRequestWithRateLimitHandling(Request request, String repositoryFullName) throws IOException {
        Response response = httpClient.newCall(request).execute();
        
        // Proactively monitor rate limit status
        monitorRateLimitStatus(response);
        
        if (!response.isSuccessful()) {
            // For non-404 errors, throw exception to trigger retry policy
            // 404 is handled separately in calling code
            if (response.code() != 404) {
                handleErrorResponse(response, repositoryFullName);
            }
        }
        
        return response;
    }
    
    /**
     * Calculate delay duration based on GitHub's rate limit reset time.
     */
    private Duration calculateRateLimitDelay(Response response) {
        String rateLimitReset = response.header("X-RateLimit-Reset");
        
        if (rateLimitReset != null) {
            try {
                long resetEpochSeconds = Long.parseLong(rateLimitReset);
                long currentEpochSeconds = Instant.now().getEpochSecond();
                long waitTimeSeconds = resetEpochSeconds - currentEpochSeconds;
                
                if (waitTimeSeconds > 0) {
                    // Cap the wait time for safety
                    long cappedWaitTime = Math.min(waitTimeSeconds, MAX_RATE_LIMIT_WAIT_SECONDS);
                    logger.info("GitHub rate limit will reset in {} seconds at {}", 
                            cappedWaitTime, formatResetTime(rateLimitReset));
                    return Duration.ofSeconds(cappedWaitTime);
                }
            } catch (NumberFormatException e) {
                logger.warn("Failed to parse rate limit reset time: {}", rateLimitReset);
            }
        }
        
        return null;
    }
    
    /**
     * Monitor and log rate limit status proactively.
     * Helps identify when we're approaching rate limits before hitting them.
     */
    private void monitorRateLimitStatus(Response response) {
        String rateLimitLimit = response.header("X-RateLimit-Limit");
        String rateLimitRemaining = response.header("X-RateLimit-Remaining");
        String rateLimitReset = response.header("X-RateLimit-Reset");
        String rateLimitUsed = response.header("X-RateLimit-Used");
        
        if (rateLimitRemaining != null && rateLimitLimit != null) {
            try {
                int remaining = Integer.parseInt(rateLimitRemaining);
                int limit = Integer.parseInt(rateLimitLimit);
                
                // Log warning when approaching rate limit
                if (remaining <= MIN_RATE_LIMIT_REMAINING_THRESHOLD) {
                    logger.warn("GitHub API rate limit low: {}/{} remaining. Resets at: {}", 
                            remaining, limit, 
                            rateLimitReset != null ? formatResetTime(rateLimitReset) : "unknown");
                } else if (logger.isDebugEnabled()) {
                    logger.debug("GitHub API rate limit status: {}/{} remaining (used: {})", 
                            remaining, limit, rateLimitUsed != null ? rateLimitUsed : "unknown");
                }
            } catch (NumberFormatException e) {
                logger.debug("Could not parse rate limit headers");
            }
        }
    }
    
    /**
     * Format the rate limit reset timestamp for logging.
     */
    private String formatResetTime(String resetEpochSeconds) {
        try {
            long epochSeconds = Long.parseLong(resetEpochSeconds);
            LocalDateTime resetTime = LocalDateTime.ofEpochSecond(epochSeconds, 0, 
                    java.time.ZoneOffset.UTC);
            return resetTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + " UTC";
        } catch (NumberFormatException e) {
            return resetEpochSeconds;
        }
    }
    
    /**
     * Parse the "next" URL from GitHub's Link header for pagination.
     * GitHub Link header format: <url>; rel="next", <url>; rel="last"
     * 
     * @param linkHeader The Link header from the response
     * @return The next page URL, or null if no next page exists
     */
    private String parseNextUrl(String linkHeader) {
        if (linkHeader == null || linkHeader.isEmpty()) {
            return null;
        }
        
        // Split by comma to handle multiple links
        String[] links = linkHeader.split(",");
        
        for (String link : links) {
            Matcher matcher = LINK_PATTERN.matcher(link.trim());
            if (matcher.find()) {
                String url = matcher.group(1);
                String rel = matcher.group(2);
                
                if ("next".equals(rel)) {
                    logger.debug("Found next page URL: {}", url);
                    return url;
                }
            }
        }
        
        logger.debug("No next page found in Link header");
        return null;
    }
    
    /**
     * Parse pagination info from GitHub's Link header.
     * Returns information about all available links (first, prev, next, last).
     * Useful for advanced pagination scenarios.
     * 
     * @param linkHeader The Link header from the response
     * @return PaginationInfo with all available URLs
     */
    @SuppressWarnings("unused")
    private PaginationInfo parsePaginationInfo(String linkHeader) {
        PaginationInfo info = new PaginationInfo();
        
        if (linkHeader == null || linkHeader.isEmpty()) {
            return info;
        }
        
        String[] links = linkHeader.split(",");
        
        for (String link : links) {
            Matcher matcher = LINK_PATTERN.matcher(link.trim());
            if (matcher.find()) {
                String url = matcher.group(1);
                String rel = matcher.group(2);
                
                switch (rel) {
                    case "next" -> info.nextUrl = url;
                    case "prev" -> info.prevUrl = url;
                    case "first" -> info.firstUrl = url;
                    case "last" -> info.lastUrl = url;
                }
            }
        }
        
        return info;
    }
    
    private Boolean handleErrorResponse(Response response, String repositoryFullName) throws IOException {
        int statusCode = response.code();
        String responseBody = response.body() != null ? response.body().string() : "No response body";
        
        String errorMessage = switch (statusCode) {
            case 401 -> "Unauthorized: Check your GitHub token";
            case 403 -> handleForbiddenError(response, responseBody);
            case 404 -> "Repository not found: " + repositoryFullName;
            case 422 -> "Unprocessable Entity: " + responseBody;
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
    
    /**
     * Helper class to hold paginated response data.
     */
    private static class PaginatedResponse {
        final List<GitHubIssue> issues;
        final String nextUrl;
        
        PaginatedResponse(List<GitHubIssue> issues, String nextUrl) {
            this.issues = issues;
            this.nextUrl = nextUrl;
        }
    }
    
    /**
     * Helper class to hold complete pagination information from Link header.
     * Useful for advanced pagination scenarios.
     */
    @SuppressWarnings("unused")
    private static class PaginationInfo {
        String firstUrl;
        String prevUrl;
        String nextUrl;
        String lastUrl;
    }
    
}
