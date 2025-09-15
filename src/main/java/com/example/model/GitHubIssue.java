package com.example.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * Represents a GitHub issue that we're syncing to our database.
 * Lombok handles all the boring getter/setter stuff for us!
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@JsonIgnoreProperties(ignoreUnknown = true)
public class GitHubIssue {
    
    @JsonProperty("id")
    @EqualsAndHashCode.Include // Include this field in equals/hashCode
    private Long id;
    
    @JsonProperty("title")
    private String title;
    
    @JsonProperty("created_at")
    @JsonDeserialize(using = LocalDateTimeDeserializer.class)
    @JsonSerialize(using = LocalDateTimeSerializer.class)
    private LocalDateTime createdAt;
    
    @JsonProperty("state")
    private String state;
    
    @JsonProperty("url")
    private String htmlUrl;
    
    // Additional metadata for sync tracking
    private LocalDateTime syncedAt;
    
    @EqualsAndHashCode.Include // Include this field in equals/hashCode
    private String repositoryFullName;
    
    // Custom constructor for creating issues with sync timestamp
    public GitHubIssue(Long id, String title, LocalDateTime createdAt, String state, String htmlUrl) {
        this.id = id;
        this.title = title;
        this.createdAt = createdAt;
        this.state = state;
        this.htmlUrl = htmlUrl;
        this.syncedAt = LocalDateTime.now();
    }
    
    /**
     * Creates a unique document ID for Firestore based on repo and issue ID.
     * Something like "microsoft_typescript_12345"
     */
    public String getDocumentId() {
        if (repositoryFullName == null || id == null) {
            throw new IllegalStateException("Need both repository name and issue ID to create document ID");
        }
        return repositoryFullName.replace("/", "_") + "_" + id;
    }
}
