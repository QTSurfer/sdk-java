package com.qtsurfer.api.sdk;

/**
 * Filters for a run's paper instruments. Null values use the server defaults.
 *
 * @param sort field to sort by
 * @param order ascending or descending order
 * @param currency restrict to this quote currency
 * @param instrument restrict to this instrument
 * @param open restrict to instruments with or without an open position
 * @param minTrades minimum number of closed trades
 * @param windows comma-separated PnL windows such as {@code 24h,7d}
 * @param limit maximum instruments per page
 * @param cursor opaque server-provided page position
 */
public record PaperInstrumentsQuery(String sort, String order, String currency, String instrument,
                                    Boolean open, Integer minTrades, String windows, Integer limit,
                                    String cursor) {
    /** Read the first page without filters. */
    public static PaperInstrumentsQuery defaults() {
        return new PaperInstrumentsQuery(null, null, null, null, null, null, null, null, null);
    }

    /** Preserve filters and read after the server's cursor. */
    public PaperInstrumentsQuery withCursor(String cursor) {
        return new PaperInstrumentsQuery(sort, order, currency, instrument, open, minTrades, windows, limit, cursor);
    }
}
