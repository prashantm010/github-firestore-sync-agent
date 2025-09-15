package com.example;

import com.example.config.SyncConfiguration;
import com.example.model.SyncResult;
import com.example.model.SyncStatus;
import com.example.service.SyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

/**
 * Main application class for the GitHub to Firestore sync agent.
 * <p>
 * Usage:
 * 1. Set required environment variables or update application.properties
 * 2. Run with repository names as arguments: java Main owner/repo1 owner/repo2
 * 3. Or run interactively for guided setup
 */
public class Main {

    private static final Logger logger = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        logger.info("Starting GitHub-Firestore Sync Agent");

        try {
            // Initialize configuration
            SyncConfiguration config = new SyncConfiguration();

            // Get repository from config (or allow override from command line)
            List<String> repositories = getRepositoriesToSync(args, config);

            if (repositories.isEmpty()) {
                logger.error("No repositories specified. Exiting.");
                printUsage();
                System.exit(1);
            }

            // Initialize sync service
            try (SyncService syncService = new SyncService(config)) {

                // Display health check
                var healthInfo = syncService.getHealthInfo();
                logger.info("Service health check: {}", healthInfo);

                if (!healthInfo.isHealthy()) {
                    logger.error("Service is not healthy. Exiting.");
                    System.exit(1);
                }

                // Perform sync for each repository
                logger.info("Starting sync for {} repositories: {}", repositories.size(), repositories);

                List<SyncResult> results = syncService.syncRepositories(repositories);

                // Display results
                displayResults(results);

                // Final summary
                long totalIssues = results.stream().mapToInt(SyncResult::getIssuesSaved).sum();
                long successfulSyncs = results.stream().mapToInt(r -> r.getStatus() == SyncStatus.SUCCESS ? 1 : 0).sum();

                logger.info("Sync completed. Successfully synced {}/{} repositories, total issues saved: {}",
                        successfulSyncs, repositories.size(), totalIssues);

                if (successfulSyncs == repositories.size()) {
                    System.exit(0);
                } else {
                    System.exit(1);
                }
            }

        } catch (Exception e) {
            logger.error("Application failed to start", e);
            System.err.println("Failed to start sync agent: " + e.getMessage());
            System.err.println("Please check your configuration and try again.");
            System.exit(1);
        }
    }

    private static List<String> getRepositoriesToSync(String[] args, SyncConfiguration config) {
        if (args.length > 0) {
            // Use command line arguments (override config)
            logger.info("Using repositories from command line: {}", Arrays.toString(args));
            return Arrays.asList(args);
        }

        // Use repository from configuration
        String configRepo = config.getGithubRepository();
        if (configRepo != null && !configRepo.trim().isEmpty()) {
            logger.info("Using repository from configuration: {}", configRepo);
            return List.of(configRepo.trim());
        }

        // Fall back to interactive mode if no config or command line args
        logger.info("No repository found in config or command line, starting interactive mode");
        return getRepositoriesInteractively();
    }

    private static List<String> getRepositoriesInteractively() {
        System.out.println("\n=== GitHub-Firestore Sync Agent ===");
        System.out.println("Enter repository names in format 'owner/repo' (one per line).");
        System.out.println("Press Enter on empty line to start sync, or 'q' to quit.\n");

        Scanner scanner = new Scanner(System.in);
        List<String> repositories = new java.util.ArrayList<>();

        while (true) {
            System.out.print("Repository (owner/repo): ");
            String input = scanner.nextLine().trim();

            if (input.isEmpty()) {
                break;
            }

            if (input.equalsIgnoreCase("q") || input.equalsIgnoreCase("quit")) {
                System.out.println("Exiting...");
                System.exit(0);
            }

            if (isValidRepositoryName(input)) {
                repositories.add(input);
                System.out.println("Added: " + input);
            } else {
                System.out.println("Invalid format. Please use 'owner/repo' format.");
            }
        }

        return repositories;
    }

    private static boolean isValidRepositoryName(String repository) {
        return repository.matches("^[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+$");
    }

    private static void displayResults(List<SyncResult> results) {
        System.out.println("\n=== Sync Results ===");

        for (SyncResult result : results) {
            System.out.printf("Repository: %s%n", result.getRepositoryFullName());
            System.out.printf("  Status: %s%n", result.getStatus());
            System.out.printf("  Issues Fetched: %d%n", result.getIssuesFetched());
            System.out.printf("  Issues Saved: %d%n", result.getIssuesSaved());
            System.out.printf("  Duplicates Skipped: %d%n", result.getDuplicatesSkipped());
            System.out.printf("  Duration: %d ms%n", result.getDurationMs());

            if (result.getErrorMessage() != null) {
                System.out.printf("  Error: %s%n", result.getErrorMessage());
            }

            System.out.println();
        }
    }

    private static void printUsage() {
        System.out.println("\nUsage:");
        System.out.println("  java -jar github-firestore-sync.jar  (uses repository from config)");
        System.out.println("  java -jar github-firestore-sync.jar owner/repo1 owner/repo2 ...  (override config)");
        System.out.println("  java -jar github-firestore-sync.jar  (interactive mode if no config)");
        System.out.println("\nRequired Configuration:");
        System.out.println("  Environment variables or application.properties:");
        System.out.println("    GITHUB_TOKEN - GitHub personal access token");
        System.out.println("    GITHUB_REPOSITORY - Repository to sync (owner/repo format)");
        System.out.println("    FIRESTORE_PROJECT_ID - Google Cloud Project ID");
        System.out.println("    FIRESTORE_SERVICE_ACCOUNT_KEY_PATH - Path to service account JSON");
        System.out.println("\nExamples:");
        System.out.println("  java -jar github-firestore-sync.jar  # Uses configured repository");
        System.out.println("  java -jar github-firestore-sync.jar microsoft/typescript  # Override config");
    }
}