package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.ExchangeListingPage;
import com.qtsurfer.api.sdk.internal.LivePageLinks;

import java.util.Optional;

/**
 * Filters for an exchange's listing events. Null values use the server defaults.
 *
 * @param segment exchange segment, or null for all segments
 * @param kind event kind, or null for all kinds
 * @param symbol instrument symbol, or null for all symbols
 * @param sinceMs oldest event time to read, in epoch milliseconds
 * @param cursor opaque position returned by the server
 * @param limit maximum events to return
 */
public record MarketListingsQuery(String segment, String kind, String symbol, Long sinceMs,
                                  String cursor, Integer limit) {
    /** Read the first page with no filters. */
    public static MarketListingsQuery defaults() {
        return new MarketListingsQuery(null, null, null, null, null, null);
    }

    /** Keep the filters and continue after this page when it has a next cursor. */
    public Optional<MarketListingsQuery> next(ExchangeListingPage page) {
        return LivePageLinks.continuation(page.getLinks())
                .map(params -> new MarketListingsQuery(
                        segment, kind, symbol, sinceMs, params.get("cursor"), limit));
    }
}
