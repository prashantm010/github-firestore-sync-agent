/**
 * All our data models live here - clean and organized!
 * 
 * Models included:
 * - GitHubIssue: Represents a GitHub issue with all the fields we need
 * - SyncResult: Tracks what happened during a sync operation  
 * - SyncStatus: Simple enum for sync states (in progress, success, failed, cancelled)
 * - SyncHealthInfo: Health check information for the entire sync system
 * - TargetSystemHealth: Health check for individual target systems (Firestore, JIRA, etc.)
 * 
 * All models use Lombok to keep the code clean and reduce boilerplate.
 * They're designed to be simple data containers that are easy to work with.
 */
package com.example.model;
