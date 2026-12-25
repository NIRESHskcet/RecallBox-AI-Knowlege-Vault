package com.recallbox.entity;

/** Values mirror the CHECK constraints in the V1 migration. */
public enum JobStatus {
    QUEUED, PROCESSING, SUCCEEDED, FAILED, CANCELLED
}
