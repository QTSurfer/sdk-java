package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.BacktestKind;
import com.qtsurfer.api.client.model.BacktestList;
import com.qtsurfer.api.sdk.internal.LivePageLinks;

import java.util.Optional;

/**
 * Filters for retained execution history, ordered most recently submitted first.
 *
 * @param kind kind of job to read, or null for all kinds
 * @param strategyId filter by a compiled strategy, or null for all strategies
 * @param limit page size, or null for the server default
 * @param cursor opaque position returned by the server, or null for the first page
 */
public record BacktestHistoryQuery(BacktestKind kind, String strategyId, Integer limit, String cursor) {
    /** Read the first page with no filters. */
    public static BacktestHistoryQuery defaults() {
        return new BacktestHistoryQuery(null, null, null, null);
    }

    /**
     * Read the next cursor without losing the filters.
     *
     * @param page the current history page
     * @return a continuation when the server returned one
     */
    public Optional<BacktestHistoryQuery> next(BacktestList page) {
        var links = page.getLinks();
        if (links == null || links.getNext() == null || links.getNext().getHref() == null) {
            return Optional.empty();
        }
        String nextCursor = LivePageLinks.queryParameters(links.getNext().getHref()).get("cursor");
        if (nextCursor == null) throw new IllegalArgumentException("Backtest history continuation has no cursor");
        return Optional.of(new BacktestHistoryQuery(kind, strategyId, limit, nextCursor));
    }
}
