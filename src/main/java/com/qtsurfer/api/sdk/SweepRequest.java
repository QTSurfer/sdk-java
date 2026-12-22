package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.ExecuteSweepAccepted;
import com.qtsurfer.api.client.model.DataSourceType;
import com.qtsurfer.api.client.model.EquityCurveRequest;
import com.qtsurfer.api.client.model.SweepBaseConfig;

import com.qtsurfer.api.sdk.internal.AttachContexts;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A parameter sweep over one instrument and one window: the same strategy run
 * once per parameter vector, scored and ranked against a single objective.
 *
 * <pre>{@code
 * SweepRequest request = SweepRequest.builder()
 *     .strategy(source)
 *     .exchangeId("binance")
 *     .instrument("BTC/USDT")
 *     .from("2026-01-01T00:00:00Z")
 *     .to("2026-02-01T00:00:00Z")
 *     .param("rsi.period", ParamAxis.range(7, 28, 1))
 *     .param("useTrendFilter", ParamAxis.of(true, false))
 *     .objective(SweepObjective.SHARPE)
 *     .build();
 * }</pre>
 *
 * <p>Against a caller-uploaded dataset, set {@code datasetId} instead of
 * {@code instrument} (and use the reserved {@code exchangeId} value
 * {@code "user"}); the two are mutually exclusive:
 *
 * <pre>{@code
 * SweepRequest request = SweepRequest.builder()
 *     .strategy(source)
 *     .exchangeId("user")
 *     .datasetId("ds_3f9a1c2e7b0d4a5f")
 *     .from("2026-01-01T00:00:00Z")
 *     .to("2026-02-01T00:00:00Z")
 *     .param("rsi.period", ParamAxis.range(7, 28, 1))
 *     .objective(SweepObjective.SHARPE)
 *     .build();
 * }</pre>
 *
 * @param strategy         strategy source code (Java), compiled once and reused by every trial
 * @param exchangeId       exchange identifier, e.g. {@code "binance"}, or the reserved value
 *                         {@code "user"} for a dataset-backed sweep
 * @param instrument       instrument symbol, e.g. {@code "BTC/USDT"}; mutually exclusive with
 *                         {@code datasetId} — exactly one of the two must be set
 * @param from             range start (ISO-8601, ISO DATE, or BASIC ISO DATE)
 * @param to               range end (same formats as {@code from}; must be {@code > from})
 * @param params           the grid: one {@link ParamAxis} per strategy property to vary. At least one
 * @param sampler          how the grid becomes the list of vectors actually run; {@code null} keeps
 *                         the platform default (the full cross product)
 * @param samples          how many vectors to draw for {@link SweepSampler#RANDOM} and
 *                         {@link SweepSampler#LHS}; ignored by {@link SweepSampler#GRID}
 * @param seed             reproducibility seed. {@code null} lets the platform generate one and report
 *                         it back on {@link ExecuteSweepAccepted#getSeed()}, so a randomly sampled
 *                         sweep can be replayed exactly by submitting the same seed again
 * @param objective        the metric to optimize and rank by; {@code null} keeps the platform default.
 *                         It is also what {@link Sweep#sensitivity()} aggregates unless told otherwise
 * @param walkForward      opt into walk-forward validation, which changes both what runs and the shape
 *                         of the answer; {@code null} runs an ordinary sweep. See {@link WalkForwardSpec}
 * @param datasetId        id of a dataset created with {@link QTSurfer#createDataset}; mutually
 *                         exclusive with {@code instrument}
 * @param datasetVersionId pins a specific past version of {@code datasetId} instead of its current
 *                         one; only valid alongside a non-null {@code datasetId}
 * @param equityCurve      which sweep trials retain curves and their default read transform;
 *                         {@code null} keeps the platform defaults
 * @param storeSignals     legacy request field; sweeps do not retain emitted signals
 * @param type             the kind of data the strategy reads, {@link DataSourceType#TICKER} (trades) or
 *                         {@link DataSourceType#KLINE} (candles); {@code null} means {@code TICKER}
 * @param baseConfig optional execution configuration, including the emulator
 * @param offset single attachment offset as a duration or ISO-8601 date-time
 * @param offsets two to sixteen attachment offsets of the same kind; incompatible with offset and walk-forward
 * @param attachDelay duration added to every attachment offset; defaults to zero
 * @param attachContext    text every run's strategy reads in {@code onAttach} through {@code getData},
 *                         {@code hasData}, {@code getDataCount} and {@code getDataKey}, as it reads a
 *                         notice's data live; never {@code null}, and empty when the strategies are
 *                         given none. One map serves the whole sweep: every parameter vector, every
 *                         offset of {@code offsets} and every walk-forward fold reads the same entries,
 *                         and the data cannot be a grid axis. Up to 32 entries, with lower-case keys
 *                         such as {@code risk.score} of at most 64 characters and values of 1 to 256
 *                         characters; the platform enforces these limits and answers {@code 400} for an
 *                         entry outside them. It is part of the sweep: the same grid with other entries
 *                         is another sweep, and the order of the entries does not matter
 * @param cadence          the width of the bars every trial reads, such as {@code "1m"} or
 *                         {@code "1h"}; {@code null} names none, and the platform then prepares at
 *                         the default of the account's plan (the dataset's own cadence for a user
 *                         dataset). A managed exchange accepts the cadences its plan includes, and
 *                         the platform answers {@code 402} for another one, so a named cadence is
 *                         never replaced; the SDK does not check the label. The cadence in effect is
 *                         {@link Sweep#getCadence()}. It is part of the sweep: the same grid at another
 *                         cadence is another sweep
 */
public record SweepRequest(
        String strategy,
        String exchangeId,
        String instrument,
        String from,
        String to,
        Map<String, ParamAxis> params,
        SweepSampler sampler,
        Integer samples,
        Long seed,
        SweepObjective objective,
        WalkForwardSpec walkForward,
        String datasetId,
        String datasetVersionId,
        EquityCurveRequest equityCurve,
        Boolean storeSignals,
        DataSourceType type,
        SweepBaseConfig baseConfig,
        String offset,
        List<String> offsets,
        String attachDelay,
        Map<String, String> attachContext,
        String cadence
) {
    /** Build a sweep request that names no cadence, so the platform prepares at its default. */
    public SweepRequest(String strategy, String exchangeId, String instrument, String from, String to,
                        Map<String, ParamAxis> params, SweepSampler sampler, Integer samples, Long seed,
                        SweepObjective objective, WalkForwardSpec walkForward, String datasetId,
                        String datasetVersionId, EquityCurveRequest equityCurve, Boolean storeSignals,
                        DataSourceType type, SweepBaseConfig baseConfig, String offset, List<String> offsets,
                        String attachDelay, Map<String, String> attachContext) {
        this(strategy, exchangeId, instrument, from, to, params, sampler, samples, seed, objective,
                walkForward, datasetId, datasetVersionId, equityCurve, storeSignals, type,
                baseConfig, offset, offsets, attachDelay, attachContext, null);
    }

    /** Build a sweep request that gives the strategies no notice data: {@code attachContext} is empty. */
    public SweepRequest(String strategy, String exchangeId, String instrument, String from, String to,
                        Map<String, ParamAxis> params, SweepSampler sampler, Integer samples, Long seed,
                        SweepObjective objective, WalkForwardSpec walkForward, String datasetId,
                        String datasetVersionId, EquityCurveRequest equityCurve, Boolean storeSignals,
                        DataSourceType type, SweepBaseConfig baseConfig, String offset, List<String> offsets,
                        String attachDelay) {
        this(strategy, exchangeId, instrument, from, to, params, sampler, samples, seed, objective,
                walkForward, datasetId, datasetVersionId, equityCurve, storeSignals, type,
                baseConfig, offset, offsets, attachDelay, Map.of());
    }

    /** Build the original sweep request with default execution and attachment settings. */
    public SweepRequest(String strategy, String exchangeId, String instrument, String from, String to,
                        Map<String, ParamAxis> params, SweepSampler sampler, Integer samples, Long seed,
                        SweepObjective objective, WalkForwardSpec walkForward, String datasetId,
                        String datasetVersionId, EquityCurveRequest equityCurve, Boolean storeSignals,
                        DataSourceType type) {
        this(strategy, exchangeId, instrument, from, to, params, sampler, samples, seed, objective,
                walkForward, datasetId, datasetVersionId, equityCurve, storeSignals, type,
                null, null, null, null);
    }

    /** Compatibility constructor for callers that predate {@code type}: a ticker sweep. */
    public SweepRequest(String strategy, String exchangeId, String instrument, String from, String to,
                        Map<String, ParamAxis> params, SweepSampler sampler, Integer samples, Long seed,
                        SweepObjective objective, WalkForwardSpec walkForward, String datasetId,
                        String datasetVersionId, EquityCurveRequest equityCurve, Boolean storeSignals) {
        this(strategy, exchangeId, instrument, from, to, params, sampler, samples, seed, objective,
                walkForward, datasetId, datasetVersionId, equityCurve, storeSignals, null);
    }
    public SweepRequest(String strategy, String exchangeId, String instrument, String from, String to,
                        Map<String, ParamAxis> params, SweepSampler sampler, Integer samples, Long seed,
                        SweepObjective objective, WalkForwardSpec walkForward, String datasetId,
                        String datasetVersionId) {
        this(strategy, exchangeId, instrument, from, to, params, sampler, samples, seed, objective,
                walkForward, datasetId, datasetVersionId, null, null, null);
    }
    /**
     * @throws NullPointerException     when a required field is missing, or when neither
     *                                  {@code instrument} nor {@code datasetId} is set
     * @throws IllegalArgumentException when the grid is empty, when both {@code instrument} and
     *                                  {@code datasetId} are set, when {@code datasetVersionId}
     *                                  is set without {@code datasetId}, or when {@code cadence}
     *                                  is blank
     */
    public SweepRequest {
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
        Objects.requireNonNull(params, "params");
        if (params.isEmpty()) {
            throw new IllegalArgumentException("params must hold at least one axis");
        }
        params = Map.copyOf(params);
        if (offsets != null) {
            offsets = List.copyOf(offsets);
            if (offsets.size() < 2 || offsets.size() > 16) {
                throw new IllegalArgumentException("offsets must contain 2 to 16 values");
            }
            if (offset != null || walkForward != null) {
                throw new IllegalArgumentException("offsets cannot be combined with offset or walkForward");
            }
        }
        type = type == null ? DataSourceType.TICKER : type;
        attachContext = attachContext == null ? Map.of() : Map.copyOf(attachContext);
        if (cadence != null && cadence.isBlank()) {
            throw new IllegalArgumentException("cadence must not be blank; leave it null to take the default");
        }
    }

    /**
     * Start building a request.
     *
     * @return a fresh builder
     */
    public static Builder builder() { return new Builder(); }

    /** Fluent builder for {@link SweepRequest}. */
    public static final class Builder {
        private String strategy;
        private String exchangeId;
        private String instrument;
        private String from;
        private String to;
        private final Map<String, ParamAxis> params = new LinkedHashMap<>();
        private SweepSampler sampler;
        private Integer samples;
        private Long seed;
        private SweepObjective objective;
        private WalkForwardSpec walkForward;
        private String datasetId;
        private String datasetVersionId;
        private EquityCurveRequest equityCurve;
        private Boolean storeSignals;
        private DataSourceType type;
        private SweepBaseConfig baseConfig;
        private String offset;
        private List<String> offsets;
        private String attachDelay;
        private final Map<String, String> attachContext = new LinkedHashMap<>();
        private String cadence;

        /**
         * @param strategy strategy source code (Java)
         * @return this builder
         */
        public Builder strategy(String strategy) { this.strategy = strategy; return this; }

        /**
         * @param exchangeId exchange identifier, e.g. {@code "binance"}
         * @return this builder
         */
        public Builder exchangeId(String exchangeId) { this.exchangeId = exchangeId; return this; }

        /**
         * @param instrument instrument symbol, e.g. {@code "BTC/USDT"}; mutually exclusive with
         *                   {@code datasetId}
         * @return this builder
         */
        public Builder instrument(String instrument) { this.instrument = instrument; return this; }

        /**
         * @param datasetId id of a dataset to backtest against instead of an exchange instrument;
         *                  mutually exclusive with {@code instrument}
         * @return this builder
         */
        public Builder datasetId(String datasetId) { this.datasetId = datasetId; return this; }

        /**
         * @param datasetVersionId pins a specific past version of {@code datasetId}; only valid
         *                         alongside a non-null {@code datasetId}
         * @return this builder
         */
        public Builder datasetVersionId(String datasetVersionId) { this.datasetVersionId = datasetVersionId; return this; }

        /**
         * @param from range start
         * @return this builder
         */
        public Builder from(String from) { this.from = from; return this; }

        /**
         * @param to range end
         * @return this builder
         */
        public Builder to(String to) { this.to = to; return this; }

        /**
         * Add one axis to the grid. Calling this twice with the same name
         * replaces the earlier axis.
         *
         * <p>The {@code name} must be the strategy property's
         * {@code @StrategyProperty(name = "...")} annotation value (e.g.
         * {@code "rsi.period"}), NOT the Java field name (e.g.
         * {@code rsiPeriod}). Using the field name is silently ignored by the
         * platform and every trial runs with the default.
         *
         * @param name the strategy property to vary (the {@code @StrategyProperty} name)
         * @param axis the values to try for it
         * @return this builder
         */
        public Builder param(String name, ParamAxis axis) {
            this.params.put(
                    Objects.requireNonNull(name, "name"),
                    Objects.requireNonNull(axis, "axis"));
            return this;
        }

        /**
         * Replace the whole grid.
         *
         * @param params one axis per strategy property to vary
         * @return this builder
         */
        public Builder params(Map<String, ParamAxis> params) {
            this.params.clear();
            this.params.putAll(Objects.requireNonNull(params, "params"));
            return this;
        }

        /**
         * @param sampler how the grid becomes the vectors actually run
         * @return this builder
         */
        public Builder sampler(SweepSampler sampler) { this.sampler = sampler; return this; }

        /**
         * @param samples vectors to draw for a random or Latin-hypercube sampler
         * @return this builder
         */
        public Builder samples(int samples) { this.samples = samples; return this; }

        /**
         * @param seed reproducibility seed; omit to let the platform pick and report one
         * @return this builder
         */
        public Builder seed(long seed) { this.seed = seed; return this; }

        /**
         * @param objective the metric to optimize and rank by
         * @return this builder
         */
        public Builder objective(SweepObjective objective) { this.objective = objective; return this; }

        /**
         * @param walkForward opt into walk-forward validation
         * @return this builder
         */
        public Builder walkForward(WalkForwardSpec walkForward) { this.walkForward = walkForward; return this; }

        /**
         * @param folds walk forward over this many folds, at platform-default in-sample share
         * @return this builder
         */
        public Builder walkForward(int folds) { return walkForward(WalkForwardSpec.of(folds)); }

        /**
         * @param equityCurve retention and default transform for sweep trial curves
         * @return this builder
         */
        public Builder equityCurve(EquityCurveRequest equityCurve) { this.equityCurve = equityCurve; return this; }

        /** Request storage of emitted signals for every sweep trial. */
        public Builder storeSignals(boolean storeSignals) { this.storeSignals = storeSignals; return this; }

        /** The kind of data the strategy reads: {@code TICKER} (the default) or {@code KLINE}. */
        public Builder type(DataSourceType type) { this.type = type; return this; }

        /** Select the execution emulator and other base configuration. */
        public Builder baseConfig(SweepBaseConfig baseConfig) { this.baseConfig = baseConfig; return this; }

        /**
         * Prepare the data at this cadence, the width of the bars every trial reads. Leave it unset
         * to take the default: the finest cadence the account's plan includes for a managed
         * exchange, or the dataset's own cadence for a user dataset. The platform refuses a cadence
         * the plan does not include with {@code 402} and one it cannot serve with {@code 400}; the SDK
         * does not check the label.
         *
         * @param cadence the cadence label, such as {@code "1m"}, {@code "15m"} or {@code "1h"}
         * @return this builder
         */
        public Builder cadence(String cadence) { this.cadence = cadence; return this; }

        /** Attach at an offset from the first data point or at an ISO-8601 date-time. */
        public Builder offset(String offset) { this.offset = offset; return this; }

        /** Run every parameter vector at two to sixteen durations or at two to sixteen date-times. */
        public Builder offsets(List<String> offsets) { this.offsets = List.copyOf(offsets); return this; }

        /** Add a duration to every chosen attachment time; the server defaults to zero. */
        public Builder attachDelay(String attachDelay) { this.attachDelay = attachDelay; return this; }

        /**
         * Give the strategy of every run one entry of notice data to read in {@code onAttach}.
         * Calling this twice with the same key replaces the earlier value.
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
         * Replace the notice data the strategy of every run reads in {@code onAttach}. An empty map
         * gives the strategies none, as leaving it out does.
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

        /**
         * Build the request.
         *
         * @return the immutable request
         */
        public SweepRequest build() {
            return new SweepRequest(
                    strategy, exchangeId, instrument, from, to,
                    params, sampler, samples, seed, objective, walkForward,
                    datasetId, datasetVersionId, equityCurve, storeSignals, type,
                    baseConfig, offset, offsets, attachDelay, attachContext, cadence);
        }
    }
}
