package com.example.service;

import com.example.config.SyncConfiguration;
import com.example.model.GitHubIssue;
import com.example.exception.FirestoreException;
import com.google.api.core.ApiFuture;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileInputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ExecutionException;

/**
 * Handles all the Firestore database operations for our GitHub issues.
 * This is where we store, retrieve, and manage GitHub issues in the cloud.
 */
public class FirestoreService {
    
    private static final Logger logger = LoggerFactory.getLogger(FirestoreService.class);
    
    private final SyncConfiguration config;
    private final Firestore db; // Let's call it 'db' - more natural
    
    public FirestoreService(SyncConfiguration config) throws IOException {
        this.config = config;
        this.db = connectToFirestore();
    }
    
    /**
     * Sets up our connection to Firestore using the service account credentials.
     * Think of this as logging into the database with our special key.
     */
    private Firestore connectToFirestore() throws IOException {
        logger.info("Connecting to Firestore project: {}", config.getFirestoreProjectId());
        
        // Read the service account key file (our "password" to access Firestore)
        try (FileInputStream keyFile = new FileInputStream(config.getServiceAccountKeyPath())) {
            GoogleCredentials creds = GoogleCredentials.fromStream(keyFile);
            
            // Build the connection with our credentials
            FirestoreOptions options = FirestoreOptions.newBuilder()
                    .setCredentials(creds)
                    .setProjectId(config.getFirestoreProjectId())
                    .build();
            
            return options.getService();
        }
    }
    
    /**
     * Saves a GitHub issue to our Firestore database. 
     * We're smart about it - if the same issue already exists, we skip it.
     */
    public boolean saveIssue(GitHubIssue issue) {
        String docId = issue.getDocumentId();
        logger.debug("Trying to save issue: {}", docId);
        
        try {
            // Get a reference to where this issue should live in the database
            DocumentReference issueDoc = db.collection(config.getFirestoreCollectionName())
                    .document(docId);
            
            // First, let's see if this issue already exists
            DocumentSnapshot existingDoc = issueDoc.get().get();
            
            if (existingDoc.exists()) {
                GitHubIssue existingIssue = convertFromFirestoreData(existingDoc.getData());
                if (existingIssue != null && areTheSameIssue(existingIssue, issue)) {
                    logger.debug("Issue {} hasn't changed, skipping save", docId);
                    return false; // Nothing new to save
                }
                logger.debug("Issue {} has updates, saving...", docId);
            } else {
                logger.debug("New issue {} - saving for first time", docId);
            }
            
            // Convert our issue object to something Firestore can understand
            Map<String, Object> issueData = convertIssueToMap(issue);
            
            // Actually save it to the database
            issueDoc.set(issueData).get(); // Wait for it to finish
            
            logger.info("✓ Saved issue #{} from {}", issue.getId(), issue.getRepositoryFullName());
            return true;
            
        } catch (InterruptedException | ExecutionException e) {
            throw new FirestoreException("Couldn't save issue: " + docId, e, "save", docId);
        }
    }
    
    /**
     * Saves a bunch of issues all at once - much faster than one by one!
     * We still skip duplicates, but we do it in bulk.
     */
    public int saveManyIssues(List<GitHubIssue> issues) {
        if (issues.isEmpty()) {
            return 0;
        }
        
        logger.info("Processing {} issues in one go...", issues.size());
        
        WriteBatch batch = db.batch(); // Think of this as preparing a shopping cart
        int actuallyNeedToSave = 0;
        
        try {
            for (GitHubIssue issue : issues) {
                String documentId = issue.getDocumentId();
                DocumentReference docRef = db.collection(config.getFirestoreCollectionName())
                        .document(documentId);
                
                // Check if document already exists
                ApiFuture<DocumentSnapshot> future = docRef.get();
                DocumentSnapshot document = future.get();
                
                boolean shouldSave = true;
                if (document.exists()) {
                    GitHubIssue existingIssue = convertFromFirestoreData(document.getData());
                    if (existingIssue != null && areTheSameIssue(existingIssue, issue)) {
                        logger.debug("Skipping duplicate issue: {}", documentId);
                        shouldSave = false;
                    }
                }
                
                if (shouldSave) {
                    Map<String, Object> issueData = convertIssueToMap(issue);
                    batch.set(docRef, issueData);
                    actuallyNeedToSave++;
                }
            }
            
            if (actuallyNeedToSave > 0) {
                // Submit our "shopping cart" to Firestore
                batch.commit().get(); // Wait for it to finish
                logger.info("✓ Saved {} new issues (skipped {} duplicates)", 
                        actuallyNeedToSave, issues.size() - actuallyNeedToSave);
            } else {
                logger.info("Nothing to save - we already had all these issues!");
            }
            
            return actuallyNeedToSave;
            
        } catch (InterruptedException | ExecutionException e) {
            throw new FirestoreException("Failed to save issues batch", e, "batch_save");
        }
    }
    
    /**
     * Retrieve an issue from Firestore by repository and issue ID.
     */
    public Optional<GitHubIssue> getIssue(String repositoryFullName, Long issueId) {
        String documentId = createDocumentId(repositoryFullName, issueId);
        
        try {
            DocumentReference docRef = db.collection(config.getFirestoreCollectionName())
                    .document(documentId);
            
            ApiFuture<DocumentSnapshot> future = docRef.get();
            DocumentSnapshot document = future.get();
            
            if (document.exists()) {
                GitHubIssue issue = convertFromFirestoreData(document.getData());
                return Optional.ofNullable(issue);
            }
            
            return Optional.empty();
            
        } catch (InterruptedException | ExecutionException e) {
            throw new FirestoreException("Failed to retrieve issue: " + documentId, e, "get", documentId);
        }
    }
    
    /**
     * Get all issues for a specific repository.
     */
    public List<GitHubIssue> getIssuesByRepository(String repositoryFullName) {
        logger.debug("Retrieving all issues for repository: {}", repositoryFullName);
        
        try {
            CollectionReference collection = db.collection(config.getFirestoreCollectionName());
            Query query = collection.whereEqualTo("repositoryFullName", repositoryFullName)
                    .orderBy("createdAt", Query.Direction.DESCENDING);
            
            ApiFuture<QuerySnapshot> future = query.get();
            QuerySnapshot querySnapshot = future.get();
            
            List<GitHubIssue> issues = new ArrayList<>();
            for (DocumentSnapshot document : querySnapshot.getDocuments()) {
                GitHubIssue issue = convertFromFirestoreData(document.getData());
                if (issue != null) {
                    issues.add(issue);
                }
            }
            
            logger.debug("Retrieved {} issues for repository: {}", issues.size(), repositoryFullName);
            return issues;
            
        } catch (InterruptedException | ExecutionException e) {
            throw new FirestoreException("Failed to retrieve issues for repository: " + repositoryFullName, e, "query");
        }
    }
    
    /**
     * Delete an issue from Firestore.
     */
    public boolean deleteIssue(String repositoryFullName, Long issueId) {
        String documentId = createDocumentId(repositoryFullName, issueId);
        
        try {
            DocumentReference docRef = db.collection(config.getFirestoreCollectionName())
                    .document(documentId);
            
            ApiFuture<WriteResult> deleteResult = docRef.delete();
            deleteResult.get(); // Wait for completion
            
            logger.info("Deleted issue #{} from repository {} from Firestore", issueId, repositoryFullName);
            return true;
            
        } catch (InterruptedException | ExecutionException e) {
            throw new FirestoreException("Failed to delete issue: " + documentId, e, "delete", documentId);
        }
    }
    
    /**
     * Get basic collection statistics.
     */
    public Map<String, Object> getCollectionStats() {
        try {
            CollectionReference collection = db.collection(config.getFirestoreCollectionName());
            ApiFuture<QuerySnapshot> future = collection.get();
            QuerySnapshot querySnapshot = future.get();
            
            Map<String, Object> stats = new HashMap<>();
            stats.put("totalDocuments", querySnapshot.size());
            stats.put("collectionName", config.getFirestoreCollectionName());
            stats.put("timestamp", LocalDateTime.now().toString());
            
            return stats;
            
        } catch (InterruptedException | ExecutionException e) {
            throw new FirestoreException("Failed to get collection statistics", e, "stats");
        }
    }
    
    // Helper method to turn our issue object into a map that Firestore likes
    private Map<String, Object> convertIssueToMap(GitHubIssue issue) {
        Map<String, Object> data = new HashMap<>();
        data.put("id", issue.getId());
        data.put("title", issue.getTitle());
        data.put("createdAt", issue.getCreatedAt() != null ? issue.getCreatedAt().toString() : null);
        data.put("state", issue.getState());
        data.put("htmlUrl", issue.getHtmlUrl());
        data.put("repositoryFullName", issue.getRepositoryFullName());
        data.put("syncedAt", issue.getSyncedAt() != null ? issue.getSyncedAt().toString() : null);
        return data;
    }
    
    // Helper method to convert Firestore data back to GitHubIssue object
    private GitHubIssue convertFromFirestoreData(Map<String, Object> data) {
        if (data == null) {
            return null;
        }
        
        GitHubIssue issue = new GitHubIssue();
        
        // Handle basic fields
        issue.setId(data.get("id") != null ? Long.valueOf(data.get("id").toString()) : null);
        issue.setTitle((String) data.get("title"));
        issue.setState((String) data.get("state"));
        issue.setHtmlUrl((String) data.get("htmlUrl"));
        issue.setRepositoryFullName((String) data.get("repositoryFullName"));
        
        // Handle LocalDateTime fields - convert from string
        String createdAtStr = (String) data.get("createdAt");
        if (createdAtStr != null && !createdAtStr.isEmpty()) {
            try {
                issue.setCreatedAt(LocalDateTime.parse(createdAtStr));
            } catch (Exception e) {
                logger.warn("Could not parse createdAt: {}", createdAtStr);
            }
        }
        
        String syncedAtStr = (String) data.get("syncedAt");
        if (syncedAtStr != null && !syncedAtStr.isEmpty()) {
            try {
                issue.setSyncedAt(LocalDateTime.parse(syncedAtStr));
            } catch (Exception e) {
                logger.warn("Could not parse syncedAt: {}", syncedAtStr);
            }
        }
        
        return issue;
    }
    
    // Quick check to see if two issues are basically the same
    private boolean areTheSameIssue(GitHubIssue existing, GitHubIssue newOne) {
        // We compare the important stuff that might change
        return Objects.equals(existing.getId(), newOne.getId()) &&
               Objects.equals(existing.getTitle(), newOne.getTitle()) &&
               Objects.equals(existing.getState(), newOne.getState()) &&
               Objects.equals(existing.getHtmlUrl(), newOne.getHtmlUrl());
    }
    
    private String createDocumentId(String repositoryFullName, Long issueId) {
        return repositoryFullName.replace("/", "_") + "_" + issueId;
    }
    
    public void close() {
        // Firestore client doesn't need explicit closing
        logger.info("Firestore service closed");
    }
}
