package com.qtsurfer.api.sdk;

/**
 * Filters shared by paper reads across owned runs. Null values use the server defaults.
 *
 * @param runId restrict to one live run
 * @param strategyId restrict to one strategy
 * @param state restrict to a live-run state
 * @param sinceMs oldest run start to include, in epoch milliseconds
 * @param currency restrict to accounts in this quote currency
 * @param limit maximum results per page
 * @param cursor opaque server-provided page position
 */
public record PaperRunsQuery(String runId, String strategyId, String state, Long sinceMs,
                             String currency, Integer limit, String cursor) {
    /** Read the first page without filters. */
    public static PaperRunsQuery defaults() {
        return new PaperRunsQuery(null, null, null, null, null, null, null);
    }

    /** Preserve filters and read after the server's cursor. */
    public PaperRunsQuery withCursor(String cursor) {
        return new PaperRunsQuery(runId, strategyId, state, sinceMs, currency, limit, cursor);
    }
}
