package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.DataSourceType;
import com.qtsurfer.api.client.model.EquityCurveOptions;
import com.qtsurfer.api.client.model.SweepBaseConfig;
import com.qtsurfer.api.sdk.internal.AttachContexts;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * A single-instrument backtest request.
 *
 * <p>Two mutually exclusive data sources. Against a managed exchange, set
 * {@code instrument} and leave {@code datasetId} unset:
 *
 * <pre>{@code
 * BacktestRequest request = BacktestRequest.builder()
 *     .strategy(source)
 *     .exchangeId("binance")
 *     .instrument("BTC/USDT")
 *     .from("2026-01-01T00:00:00Z")
 *     .to("2026-02-01T00:00:00Z")
 *     .build();
 * }</pre>
 *
 * <p>Against a caller-uploaded dataset, set {@code datasetId} instead (and use
 * the reserved {@code exchangeId} value {@code "user"}); {@code instrument} is
 * left unset since it comes from the dataset itself. {@code datasetVersionId}
 * is optional and pins a specific past version instead of the dataset's
 * current one:
 *
 * <pre>{@code
 * BacktestRequest request = BacktestRequest.builder()
 *     .strategy(source)
 *     .exchangeId("user")
 *     .datasetId("ds_3f9a1c2e7b0d4a5f")
 *     .from("2026-01-01T00:00:00Z")
 *     .to("2026-02-01T00:00:00Z")
 *     .build();
 * }</pre>
 *
 * @param strategy         strategy source code (Java)
 * @param exchangeId       exchange identifier, e.g. {@code "binance"}, or the reserved value
 *                         {@code "user"} for a dataset-backed request
 * @param instrument       instrument symbol, e.g. {@code "BTC/USDT"}; mutually exclusive with
 *                         {@code datasetId} — exactly one of the two must be set
 * @param from             range start (ISO-8601, ISO DATE, or BASIC ISO DATE)
 * @param to               range end (same formats as {@code from}; must be {@code > from})
 * @param storeSignals     when {@code Boolean.TRUE}, the platform stores the signals the strategy emits to object storage
 *                         and the result includes {@code signalsUrl} / {@code signalsId}; {@code null} keeps the server default
 * @param datasetId        id of a dataset created with {@link QTSurfer#createDataset}; mutually
 *                         exclusive with {@code instrument}
 * @param datasetVersionId pins a specific past version of {@code datasetId} instead of its current
 *                         one; only valid alongside a non-null {@code datasetId}
 * @param equityCurve      requested server-side transform for the inline result curve; {@code null}
 *                         keeps the platform defaults
 * @param baseConfig       optional execution capital, fee, and position configuration; {@code null}
 *                         keeps the platform defaults
 * @param params           scalar strategy properties for this run; an empty map keeps every
 *                         declared property at its default
 * @param type             the kind of data the strategy reads, {@link DataSourceType#TICKER} (trades) or
 *                         {@link DataSourceType#KLINE} (candles); {@code null} means
 *                         {@code TICKER}. A strategy that reads candles needs {@code KLINE}, and over a
 *                         user dataset that dataset's version must hold candles
 * @param offset optional duration from the first data point or ISO-8601 date-time
 * @param attachDelay optional duration added to the offset; defaults to zero
 * @param attachContext    text the strategy reads in {@code onAttach} through {@code getData},
 *                         {@code hasData}, {@code getDataCount} and {@code getDataKey}, as it reads a
 *                         notice's data live; never {@code null}, and empty when the strategy is given
 *                         none. Up to 32 entries, with lower-case keys such as {@code risk.score} of at
 *                         most 64 characters and values of 1 to 256 characters; the platform enforces
 *                         these limits and answers {@code 400} for an entry outside them. It is part of
 *                         the run: the same request with other entries is another run, and the order of
 *                         the entries does not matter
 * @param cadence          the width of the bars the strategy reads, such as {@code "1m"} or
 *                         {@code "1h"}; {@code null} names none, and the platform then prepares at
 *                         the default of the account's plan (the dataset's own cadence for a user
 *                         dataset). A managed exchange accepts the cadences its plan includes, and
 *                         the platform answers {@code 402} for another one, so a named cadence is
 *                         never replaced; the SDK does not check the label. The cadence in effect is
 *                         {@link Backtest#cadence()}. It is part of the run: the same request at
 *                         another cadence is another run
 */
public record BacktestRequest(
        String strategy,
        String exchangeId,
        String instrument,
        String from,
        String to,
        Boolean storeSignals,
        String datasetId,
        String datasetVersionId,
        EquityCurveOptions equityCurve,
        SweepBaseConfig baseConfig,
        Map<String, Object> params,
        DataSourceType type,
        String offset,
        String attachDelay,
        Map<String, String> attachContext,
        String cadence
) {
    /** Build a request that names no cadence, so the platform prepares at its default. */
    public BacktestRequest(String strategy, String exchangeId, String instrument, String from, String to,
                           Boolean storeSignals, String datasetId, String datasetVersionId,
                           EquityCurveOptions equityCurve, SweepBaseConfig baseConfig,
                           Map<String, Object> params, DataSourceType type, String offset, String attachDelay,
                           Map<String, String> attachContext) {
        this(strategy, exchangeId, instrument, from, to, storeSignals, datasetId, datasetVersionId,
                equityCurve, baseConfig, params, type, offset, attachDelay, attachContext, null);
    }

    /** Build a request that gives the strategy no notice data: {@code attachContext} is empty. */
    public BacktestRequest(String strategy, String exchangeId, String instrument, String from, String to,
                           Boolean storeSignals, String datasetId, String datasetVersionId,
                           EquityCurveOptions equityCurve, SweepBaseConfig baseConfig,
                           Map<String, Object> params, DataSourceType type, String offset, String attachDelay) {
        this(strategy, exchangeId, instrument, from, to, storeSignals, datasetId, datasetVersionId,
                equityCurve, baseConfig, params, type, offset, attachDelay, Map.of());
    }

    /** Build the original single-instrument request with the default attachment time. */
    public BacktestRequest(String strategy, String exchangeId, String instrument, String from, String to,
                           Boolean storeSignals, String datasetId, String datasetVersionId,
                           EquityCurveOptions equityCurve, SweepBaseConfig baseConfig,
                           Map<String, Object> params, DataSourceType type) {
        this(strategy, exchangeId, instrument, from, to, storeSignals, datasetId, datasetVersionId,
                equityCurve, baseConfig, params, type, null, null);
    }

    /** Compatibility constructor for callers that predate {@code type}: a ticker run. */
    public BacktestRequest(String strategy, String exchangeId, String instrument, String from, String to,
                           Boolean storeSignals, String datasetId, String datasetVersionId,
                           EquityCurveOptions equityCurve, SweepBaseConfig baseConfig, Map<String, Object> params) {
        this(strategy, exchangeId, instrument, from, to, storeSignals, datasetId, datasetVersionId,
                equityCurve, baseConfig, params, null);
    }
    public BacktestRequest(String strategy, String exchangeId, String instrument, String from, String to,
                           Boolean storeSignals, String datasetId, String datasetVersionId) {
        this(strategy, exchangeId, instrument, from, to, storeSignals, datasetId, datasetVersionId,
                null, null, Map.of());
    }

    /** Compatibility constructor for callers that set an equity-curve transform. */
    public BacktestRequest(String strategy, String exchangeId, String instrument, String from, String to,
                           Boolean storeSignals, String datasetId, String datasetVersionId,
                           EquityCurveOptions equityCurve) {
        this(strategy, exchangeId, instrument, from, to, storeSignals, datasetId, datasetVersionId,
                equityCurve, null, Map.of());
    }
    public BacktestRequest {
        Objects.requireNonNull(strategy, "strategy");
        Objects.requireNonNull(exchangeId, "exchangeId");
        if (instrument == null && datasetId == null) {
            Objects.requireNonNull(instrument, "instrument");
        }
        if (instrument != null && datasetId != null) {
            throw new IllegalArgumentException("instrument and datasetId are mutually exclusive");
        }
        if (datasetVersionId != null && datasetId == null) {
            throw new IllegalArgumentException("datasetVersionId requires datasetId");
        }
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        params = params == null ? Map.of() : Map.copyOf(params);
        type = type == null ? DataSourceType.TICKER : type;
        attachContext = attachContext == null ? Map.of() : Map.copyOf(attachContext);
        if (cadence != null && cadence.isBlank()) {
            throw new IllegalArgumentException("cadence must not be blank; leave it null to take the default");
        }
        if (params.size() > 64) {
            throw new IllegalArgumentException("params may hold at most 64 properties");
        }
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            if (entry.getKey().isBlank()) {
                throw new IllegalArgumentException("params keys must not be blank");
            }
            Object value = entry.getValue();
            if (!(value instanceof Number) && !(value instanceof String) && !(value instanceof Boolean)) {
                throw new IllegalArgumentException("params values must be numbers, strings, or booleans");
            }
        }
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private String strategy;
        private String exchangeId;
        private String instrument;
        private String from;
        private String to;
        private Boolean storeSignals;
        private String datasetId;
        private String datasetVersionId;
        private EquityCurveOptions equityCurve;
        private SweepBaseConfig baseConfig;
        private final Map<String, Object> params = new LinkedHashMap<>();
        private DataSourceType type;
        private String offset;
        private String attachDelay;
        private final Map<String, String> attachContext = new LinkedHashMap<>();
        private String cadence;

        public Builder strategy(String strategy) { this.strategy = strategy; return this; }
        public Builder exchangeId(String exchangeId) { this.exchangeId = exchangeId; return this; }
        public Builder instrument(String instrument) { this.instrument = instrument; return this; }
        public Builder from(String from) { this.from = from; return this; }
        public Builder to(String to) { this.to = to; return this; }
        public Builder storeSignals(boolean storeSignals) { this.storeSignals = storeSignals; return this; }
        public Builder datasetId(String datasetId) { this.datasetId = datasetId; return this; }
        public Builder datasetVersionId(String datasetVersionId) { this.datasetVersionId = datasetVersionId; return this; }
        /**
         * @param equityCurve requested server-side transform for the inline result curve
         * @return this builder
         */
        public Builder equityCurve(EquityCurveOptions equityCurve) { this.equityCurve = equityCurve; return this; }
        /**
         * @param baseConfig optional execution capital, fee, and position configuration
         * @return this builder
         */
        public Builder baseConfig(SweepBaseConfig baseConfig) { this.baseConfig = baseConfig; return this; }
        /**
         * @param type the kind of data the strategy reads: {@code TICKER} (the default) or {@code KLINE}
         * @return this builder
         */
        public Builder type(DataSourceType type) { this.type = type; return this; }
        /** Add or replace one scalar strategy property for this run. */
        public Builder param(String name, Object value) {
            this.params.put(Objects.requireNonNull(name, "name"), Objects.requireNonNull(value, "value"));
            return this;
        }
        /** Replace the scalar strategy properties for this run. */
        public Builder params(Map<String, Object> params) {
            this.params.clear();
            this.params.putAll(Objects.requireNonNull(params, "params"));
            return this;
        }

        /**
         * Prepare the data at this cadence, the width of the bars the strategy reads. Leave it unset
         * to take the default: the finest cadence the account's plan includes for a managed
         * exchange, or the dataset's own cadence for a user dataset. The platform refuses a cadence
         * the plan does not include with {@code 402} and one it cannot serve with {@code 400}; the SDK
         * does not check the label.
         *
         * @param cadence the cadence label, such as {@code "1m"}, {@code "15m"} or {@code "1h"}
         * @return this builder
         */
        public Builder cadence(String cadence) { this.cadence = cadence; return this; }

        /** Attach at a duration from the first data point or at an ISO-8601 date-time. */
        public Builder offset(String offset) { this.offset = offset; return this; }

        /** Add a duration to the chosen attachment time; the server defaults to zero. */
        public Builder attachDelay(String attachDelay) { this.attachDelay = attachDelay; return this; }

        /**
         * Give the strategy one entry of notice data to read in {@code onAttach}. Calling this twice
         * with the same key replaces the earlier value.
         *
         * @param key   lower-case key such as {@code risk.score}, at most 64 characters
         * @param value text of 1 to 256 characters; a number is sent as text, for example {@code "72"}
         * @return this builder
         */
        public Builder attachContext(String key, String value) {
            this.attachContext.put(
                    Objects.requireNonNull(key, "key"),
                    Objects.requireNonNull(value, "value"));
            return this;
        }

        /**
         * Add notice data as a text, number, or boolean. Numbers and booleans are normalized
         * to the text the strategy reads. Pass text to preserve trailing zeros or precision.
         *
         * @param key case-sensitive notice key
         * @param value text, finite number, or boolean
         * @return this builder
         */
        public Builder attachContext(String key, Object value) {
            return attachContext(key, AttachContexts.text(value));
        }

        /**
         * Replace the notice data the strategy reads in {@code onAttach}. An empty map gives the
         * strategy none, as leaving it out does.
         *
         * @param attachContext the entries, with text, number, or boolean values
         * @return this builder
         */
        public Builder attachContext(Map<String, ?> attachContext) {
            var entries = new LinkedHashMap<String, String>();
            Objects.requireNonNull(attachContext, "attachContext").forEach(
                    (key, value) -> entries.put(Objects.requireNonNull(key, "key"), AttachContexts.text(value)));
            this.attachContext.clear();
            this.attachContext.putAll(entries);
            return this;
        }

        public BacktestRequest build() {
            return new BacktestRequest(
                    strategy, exchangeId, instrument, from, to, storeSignals, datasetId, datasetVersionId,
                    equityCurve, baseConfig, params, type, offset, attachDelay, attachContext, cadence);
        }
    }
}
