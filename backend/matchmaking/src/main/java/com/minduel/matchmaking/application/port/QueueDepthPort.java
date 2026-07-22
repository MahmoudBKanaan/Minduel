package com.minduel.matchmaking.application.port;

/**
 * Current queue depths for admission control (KB §18.1 queues and matching). Counts are server-side
 * only — never exposed as anti-abuse thresholds to clients.
 */
public interface QueueDepthPort {
    /** Approximate total memberships across all partitions. */
    long globalQueueDepth();

    /** Memberships in one partition sorted set. */
    long partitionDepth(String partitionKey);
}
