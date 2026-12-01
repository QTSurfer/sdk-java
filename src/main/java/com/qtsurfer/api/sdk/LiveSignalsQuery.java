package com.qtsurfer.api.sdk;

/** Optional filters and cursor for one page of retained live signals. */
public record LiveSignalsQuery(Long sinceMs, String instrument, String type, String cursor, Integer limit,
                               String instrumentId, String kind, String order) {

    /** Build the oldest-first query supported in earlier SDK releases. */
    public LiveSignalsQuery(Long sinceMs, String instrument, String type, String cursor, Integer limit) {
        this(sinceMs, instrument, type, cursor, limit, null, null, null);
    }

    /** Validate filters that cannot be combined. */
    public LiveSignalsQuery {
        if (instrument != null && instrumentId != null) {
            throw new IllegalArgumentException("Use either instrument or instrumentId");
        }
        if (order != null && !order.equals("asc") && !order.equals("desc")) {
            throw new IllegalArgumentException("Signal order must be asc or desc");
        }
    }

    /** Create a builder for a retained-signal query. */
    public static Builder builder() { return new Builder(); }

    /** Fluent builder for {@link LiveSignalsQuery}. */
    public static final class Builder {
        private Long sinceMs;
        private String instrument;
        private String type;
        private String cursor;
        private Integer limit;
        private String instrumentId;
        private String kind;
        private String order;

        /** Set the inclusive lower event-time bound in epoch milliseconds. */
        public Builder sinceMs(Long sinceMs) { this.sinceMs = sinceMs; return this; }
        /** Filter to one instrument, wildcard, or comma-separated instruments. */
        public Builder instrument(String instrument) { this.instrument = instrument; return this; }
        /** Filter by signal type, such as {@code paper}. */
        public Builder type(String type) { this.type = type; return this; }
        /** Continue from an opaque server-provided cursor. */
        public Builder cursor(String cursor) { this.cursor = cursor; return this; }
        /** Set the maximum number of signals in the page. */
        public Builder limit(Integer limit) { this.limit = limit; return this; }

        /** Filter by case-sensitive instrument IDs, separated with commas. */
        public Builder instrumentId(String instrumentId) { this.instrumentId = instrumentId; return this; }
        /** Filter by one or more exact signal kinds, separated with commas. */
        public Builder kind(String kind) { this.kind = kind; return this; }
        /** Set the order to {@code asc} or {@code desc}. Descending reads do not wait. */
        public Builder order(String order) { this.order = order; return this; }

        /** Build the query; omitted values use API defaults. */
        public LiveSignalsQuery build() {
            return new LiveSignalsQuery(sinceMs, instrument, type, cursor, limit, instrumentId, kind, order);
        }
    }
}
