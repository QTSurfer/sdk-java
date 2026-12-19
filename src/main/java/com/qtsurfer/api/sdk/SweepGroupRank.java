package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.ExecuteSweepGroupResult;

/**
 * How a sweep group's leaderboard is ordered. Set it through
 * {@link SweepGroupOptions.Builder#rank(SweepGroupRank)} for the poll behind
 * {@link SweepGroup#await()}, or pass it to {@link SweepGroup#getResult(SweepGroupRank)} to read
 * the same group in another order; leaving it unset sends no preference and takes
 * {@link #WIN_RATE}.
 *
 * <p>The group's leaderboard is ranked by the group's own figures, never by the sweep objective,
 * which still orders each dataset's own sweep. Each order is a list of keys, all descending, and
 * {@link ExecuteSweepGroupResult#getRank()} says which one the answer is in. In all three:
 *
 * <ul>
 *   <li>a vector with at least one entry comes before one with none;</li>
 *   <li>a {@code profitRatio} that is absent because no entry lost counts as the highest value,
 *       so the vector that never lost ranks above every vector with a finite ratio;</li>
 *   <li>a vector that aborted on any dataset goes last, after every other vector;</li>
 *   <li>{@code gridIx}, ascending, settles a tie on every key.</li>
 * </ul>
 */
public enum SweepGroupRank {

    /**
     * Order by {@code winRate} (the share of datasets where the vector gained), then
     * {@code profitRatio}, then {@code totalPnlPct}. This is the platform default.
     */
    WIN_RATE("winRate"),

    /** Order by {@code profitRatio}, then {@code winRate}, then {@code totalPnlPct}. */
    PROFIT_RATIO("profitRatio"),

    /** Order by {@code totalPnlPct}, then {@code winRate}, then {@code profitRatio}. */
    TOTAL("total");

    private final String wire;

    SweepGroupRank(String wire) {
        this.wire = wire;
    }

    /**
     * Internal: the value sent as the {@code rank} query parameter. Exposed so the SDK's own
     * helpers can pass it through without re-encoding.
     *
     * @return the wire token for this order
     */
    public String wire() {
        return wire;
    }
}
