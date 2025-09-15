# GitHub to Firestore Sync Agent

A robust Java application that synchronizes GitHub repository issues with Google Firestore, featuring extensible architecture for multiple target systems like JIRA.

## Features

- **GitHub Integration**: Fetches the N most recent issues from GitHub repositories using REST API
- **Firestore Storage**: Stores issues in Firestore with duplicate prevention
- **Retry Logic**: Comprehensive error handling and retry mechanisms for network issues
- **Extensible Design**: Plugin architecture supporting multiple target systems (Firestore, JIRA, etc.)
- **Batch Operations**: Efficient bulk processing for large repositories
- **Health Monitoring**: Built-in health checks and monitoring
- **Configuration Flexibility**: Environment variables and properties file support

## Quick Start

### Prerequisites

- Java 19 or higher
- Maven 3.6+
- GitHub Personal Access Token
- Google Cloud Project with Firestore enabled
- Service Account JSON key file

### Configuration

1. **Create GitHub Personal Access Token**:
   - Go to GitHub Settings → Developer settings → Personal access tokens
   - Create token with `repo` scope

2. **Setup Google Cloud Firestore**:
   - Create a Google Cloud Project
   - Enable Firestore API
   - Create a Service Account with Firestore permissions
   - Download the service account JSON key

3. **Configure the application**:

Set environment variables:
```bash
export GITHUB_TOKEN="your_github_personal_access_token"
export FIRESTORE_PROJECT_ID="your-gcp-project-id"
export FIRESTORE_SERVICE_ACCOUNT_KEY_PATH="/path/to/serviceAccountKey.json"
```

Or edit `src/main/resources/application.properties`:
```properties
github.token=your_github_personal_access_token
firestore.project.id=your-gcp-project-id
firestore.service.account.key.path=/path/to/serviceAccountKey.json
```

### Running the Application

```bash
# Build the project
mvn clean compile

# Run with specific repositories
mvn exec:java -Dexec.mainClass="com.example.Main" -Dexec.args="microsoft/typescript facebook/react"

# Or run interactively
mvn exec:java -Dexec.mainClass="com.example.Main"
```

### Building JAR

```bash
# Create executable JAR
mvn clean package

# Run JAR
java -jar target/github-firestore-sync-final-1.0-SNAPSHOT.jar owner/repo1 owner/repo2
```

## Architecture

### Core Components

1. **GitHubService**: Handles GitHub API interactions with retry logic
2. **FirestoreService**: Manages Firestore operations and duplicate prevention
3. **SyncService**: Orchestrates the complete sync workflow
4. **SyncConfiguration**: Centralized configuration management

### Extensible Design

The application uses an adapter pattern to support multiple target systems:

```java
public interface TargetSystemAdapter {
    String saveIssue(GitHubIssue issue, Map<String, Object> targetContext);
    Map<Long, String> saveIssuesBatch(List<GitHubIssue> issues, Map<String, Object> targetContext);
    boolean issueExists(Long githubIssueId, Map<String, Object> targetContext);
    // ... more methods
}
```

#### Supported Adapters

- **FirestoreAdapter**: Stores issues in Google Firestore
- **JiraAdapter**: Creates JIRA issues from GitHub issues

### Issue Data Model

```java
public class GitHubIssue {
    private Long id;              // GitHub issue ID
    private String title;         // Issue title
    private LocalDateTime createdAt; // Creation timestamp
    private String state;         // open/closed
    private String htmlUrl;       // GitHub issue URL
    private String repositoryFullName; // owner/repo
    private LocalDateTime syncedAt;    // Last sync timestamp
}
```

## Configuration Options

| Property | Environment Variable | Default | Description |
|----------|---------------------|---------|-------------|
| `github.token` | `GITHUB_TOKEN` | - | GitHub personal access token |
| `github.base.url` | `GITHUB_BASE_URL` | https://api.github.com | GitHub API base URL |
| `github.max.issues` | `GITHUB_MAX_ISSUES` | 5 | Max issues per sync |
| `firestore.project.id` | `FIRESTORE_PROJECT_ID` | - | GCP Project ID |
| `firestore.collection.name` | `FIRESTORE_COLLECTION_NAME` | github_issues | Firestore collection |
| `firestore.service.account.key.path` | `FIRESTORE_SERVICE_ACCOUNT_KEY_PATH` | - | Service account JSON path |
| `retry.max.attempts` | `RETRY_MAX_ATTEMPTS` | 3 | Maximum retry attempts |
| `retry.delay.seconds` | `RETRY_DELAY_SECONDS` | 2 | Delay between retries |
| `request.timeout.seconds` | `REQUEST_TIMEOUT_SECONDS` | 30 | HTTP request timeout |

## Error Handling

The application handles various error scenarios:

- **Network failures**: Automatic retry with exponential backoff
- **Rate limiting**: Detects GitHub rate limits and provides reset information
- **Authentication errors**: Clear error messages for token issues
- **Firestore errors**: Robust error handling for database operations

## Extending to Other Systems

### Adding JIRA Support

To sync GitHub issues to JIRA:

1. Configure JIRA adapter:
```java
Map<String, Object> jiraConfig = Map.of(
    "jiraBaseUrl", "https://company.atlassian.net",
    "jiraUsername", "user@company.com",
    "jiraApiToken", "your_jira_api_token",
    "defaultProjectKey", "PROJ",
    "defaultIssueType", "Task"
);

JiraAdapter jiraAdapter = new JiraAdapter();
jiraAdapter.initialize(jiraConfig);
```

2. Use the adapter in sync process:
```java
Map<String, Object> targetContext = Map.of("projectKey", "MYPROJECT");
String jiraIssueKey = jiraAdapter.saveIssue(githubIssue, targetContext);
```

### Creating Custom Adapters

Implement the `TargetSystemAdapter` interface:

```java
public class CustomSystemAdapter implements TargetSystemAdapter {
    @Override
    public String getSystemName() {
        return "CustomSystem";
    }
    
    @Override
    public String saveIssue(GitHubIssue issue, Map<String, Object> targetContext) {
        // Transform and save issue to your system
        return "custom-issue-id";
    }
    
    // Implement other required methods...
}
```

## Multi-User/Multi-System Design

For supporting multiple users with different target systems:

1. **User Configuration**: Store user preferences and target system configurations
2. **Multi-Tenant Architecture**: Separate sync jobs per user/organization
3. **Webhook Integration**: Real-time sync triggered by GitHub webhooks
4. **Queue System**: Process sync jobs asynchronously

Example multi-user configuration:
```java
Map<String, UserSyncConfig> userConfigs = Map.of(
    "user1", new UserSyncConfig(
        List.of("user1/repo1", "user1/repo2"),
        new JiraAdapter(),
        Map.of("projectKey", "USER1")
    ),
    "user2", new UserSyncConfig(
        List.of("user2/repo1"),
        new FirestoreAdapter(),
        Map.of("collection", "user2_issues")
    )
);
```

## Monitoring and Logging

- **Structured Logging**: JSON-formatted logs for easy parsing
- **Health Endpoints**: Built-in health checks for all components
- **Metrics**: Sync statistics and performance metrics
- **Error Tracking**: Comprehensive error reporting and alerting

## Testing

```bash
# Run all tests
mvn test

# Run specific test class
mvn test -Dtest=GitHubServiceTest
```

## Contributing

1. Fork the repository
2. Create a feature branch: `git checkout -b feature/new-feature`
3. Commit changes: `git commit -am 'Add new feature'`
4. Push to the branch: `git push origin feature/new-feature`
5. Submit a pull request

## License

This project is licensed under the MIT License - see the LICENSE file for details.

## Troubleshooting

### Common Issues

1. **"Missing artifact com.google.cloud:google-cloud-firestore"**
   - Ensure Maven can access central repositories
   - Try `mvn clean install -U` to force update

2. **"Unauthorized: Check your GitHub token"**
   - Verify token has correct permissions
   - Check token hasn't expired

3. **"Firestore project not found"**
   - Verify project ID is correct
   - Ensure Firestore API is enabled
   - Check service account permissions

4. **Rate limiting errors**
   - GitHub allows 5000 requests/hour for authenticated requests
   - Consider reducing sync frequency for large repositories

### Performance Tuning

- Adjust `github.max.issues` based on repository size
- Increase `request.timeout.seconds` for slow networks
- Use batch operations for better Firestore performance
- Monitor rate limiting and adjust sync frequency accordingly
