package com.qtsurfer.api.sdk;

/**
 * Options for reading curves across paper runs. Null values use the server defaults.
 *
 * @param groupBy aggregate by currency or read one curve per account
 * @param interval interval for totals grouped by currency
 * @param fromMs earliest curve timestamp in epoch milliseconds
 * @param untilMs latest curve timestamp in epoch milliseconds
 * @param points maximum points per curve
 * @param runs filters and pagination for the underlying paper accounts
 */
public record PaperCurvesQuery(String groupBy, String interval, Long fromMs, Long untilMs,
                               Integer points, PaperRunsQuery runs) {
    /** Read currency totals over the available history with the default interval. */
    public static PaperCurvesQuery defaults() {
        return new PaperCurvesQuery(null, null, null, null, null, PaperRunsQuery.defaults());
    }
}
