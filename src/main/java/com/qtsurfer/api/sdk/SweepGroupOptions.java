package com.qtsurfer.api.sdk;

import java.time.Duration;
import java.util.function.Consumer;

/**
 * Tuning knobs for a sweep group invocation, see
 * {@link QTSurfer#executeSweepGroup(SweepGroupRequest, SweepGroupOptions)}.
 *
 * @param onProgress      callback fired on stage transitions and after each poll (nullable)
 * @param pollInterval    initial interval between status polls; the SDK backs off exponentially
 *                        up to {@code maxPollInterval}
 * @param maxPollInterval upper bound of the exponential backoff
 * @param timeout         timeout of the execute stage; {@code null} disables. A group is a sweep per
 *                        dataset, so the stage legitimately outlasts a single sweep. When it
 *                        elapses, {@link SweepGroup#await()} completes exceptionally with
 *                        {@link com.qtsurfer.api.sdk.errors.QTSTimeoutError} but the group keeps
 *                        running, and it keeps counting as one of the account's running executions
 *                        until a read shows it has ended or it is cancelled
 * @param rank            the order of the leaderboard the poll reads. {@code null} sends no
 *                        preference and takes the platform default, {@link SweepGroupRank#WIN_RATE}
 * @param rankMetrics      comma-separated metrics, highest priority first, exclusive with {@code rank}
 */
public record SweepGroupOptions(
        Consumer<SweepGroupProgressEvent> onProgress,
        Duration pollInterval,
        Duration maxPollInterval,
        Duration timeout,
        SweepGroupRank rank,
        String rankMetrics
) {
    /** Retain the single-metric rank constructor. */
    public SweepGroupOptions(Consumer<SweepGroupProgressEvent> onProgress, Duration pollInterval,
                             Duration maxPollInterval, Duration timeout, SweepGroupRank rank) {
        this(onProgress, pollInterval, maxPollInterval, timeout, rank, null);
    }

    /** Initial interval between polls when none is configured. */
    public static final Duration DEFAULT_POLL_INTERVAL = SweepOptions.DEFAULT_POLL_INTERVAL;
    /** Upper bound of the exponential backoff when none is configured. */
    public static final Duration DEFAULT_MAX_POLL_INTERVAL = SweepOptions.DEFAULT_MAX_POLL_INTERVAL;

    /**
     * Defaults: no progress callback, no stage timeout, and the platform's own leaderboard order.
     * The poll intervals are those of {@link SweepOptions#defaults()}.
     *
     * @return the default options
     */
    public static SweepGroupOptions defaults() {
        return new SweepGroupOptions(
                null, DEFAULT_POLL_INTERVAL, DEFAULT_MAX_POLL_INTERVAL, null, null);
    }

    /**
     * Start building options.
     *
     * @return a fresh builder
     */
    public static Builder builder() { return new Builder(); }

    /** Fills in the default poll intervals when either is left {@code null}. */
    public SweepGroupOptions {
        if (rank != null && rankMetrics != null) {
            throw new IllegalArgumentException("Use rank or rankMetrics");
        }
        if (pollInterval == null) pollInterval = DEFAULT_POLL_INTERVAL;
        if (maxPollInterval == null) maxPollInterval = DEFAULT_MAX_POLL_INTERVAL;
    }

    /** Return the requested metric order, or null to use the platform default. */
    public String rankQuery() {
        return rank != null ? rank.wire() : rankMetrics;
    }

    /** Fluent builder for {@link SweepGroupOptions}. */
    public static final class Builder {
        private Consumer<SweepGroupProgressEvent> onProgress;
        private Duration pollInterval = DEFAULT_POLL_INTERVAL;
        private Duration maxPollInterval = DEFAULT_MAX_POLL_INTERVAL;
        private Duration timeout;
        private SweepGroupRank rank;
        private String rankMetrics;

        /**
         * @param onProgress callback for stage transitions and poll updates
         * @return this builder
         */
        public Builder onProgress(Consumer<SweepGroupProgressEvent> onProgress) { this.onProgress = onProgress; return this; }

        /**
         * @param pollInterval initial interval between status polls
         * @return this builder
         */
        public Builder pollInterval(Duration pollInterval) { this.pollInterval = pollInterval; return this; }

        /**
         * @param maxPollInterval upper bound of the exponential backoff
         * @return this builder
         */
        public Builder maxPollInterval(Duration maxPollInterval) { this.maxPollInterval = maxPollInterval; return this; }

        /**
         * @param timeout timeout of the execute stage; {@code null} disables
         * @return this builder
         */
        public Builder timeout(Duration timeout) { this.timeout = timeout; return this; }

        /**
         * @param rank the order of the leaderboard the poll reads; {@code null} takes the platform
         *             default
         * @return this builder
         */
        public Builder rank(SweepGroupRank rank) { this.rank = rank; return this; }

        /**
         * @param rankMetrics comma-separated ranking metrics, highest priority first
         * @return this builder
         */
        public Builder rankMetrics(String rankMetrics) { this.rankMetrics = rankMetrics; return this; }

        /**
         * Build the options.
         *
         * @return the immutable options
         */
        public SweepGroupOptions build() {
            return new SweepGroupOptions(onProgress, pollInterval, maxPollInterval, timeout, rank, rankMetrics);
        }
    }
}
