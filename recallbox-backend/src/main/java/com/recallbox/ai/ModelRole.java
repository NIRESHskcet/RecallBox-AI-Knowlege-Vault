package com.recallbox.ai;

/** Business code asks for a role; the provider decides which concrete model serves it (configurable, never hardcoded). */
public enum ModelRole {
    /** Summaries and automatic tagging (cheap, high-throughput model). */
    SUMMARY,
    /** Grounded question answering. */
    ASSISTANT
}
