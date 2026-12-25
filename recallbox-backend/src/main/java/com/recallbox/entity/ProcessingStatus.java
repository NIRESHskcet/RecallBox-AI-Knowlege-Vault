package com.recallbox.entity;

/** Values mirror the CHECK constraints in the V1 migration. */
public enum ProcessingStatus {
    QUEUED, PROCESSING, READY, PARTIAL, FAILED
}
