package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.DataSourceType;
import com.qtsurfer.api.client.model.EquityCurveRequest;
import com.qtsurfer.api.client.model.SweepBaseConfig;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One parameter sweep over several of the caller's own datasets, ranked by how each parameter
 * vector did across all of them rather than on a single one. Each dataset gets an ordinary sweep
 * with the same grid, the same seed and the same {@code baseConfig}, over the whole span of its
 * current version.
 *
 * <p>Name the datasets in exactly one of two ways. A collection, optionally less some of its
 * datasets:
 *
 * <pre>{@code
 * SweepGroupRequest request = SweepGroupRequest.builder()
 *     .strategy(source)
 *     .collectionId("dc_3f9a1c2e7b0d4a5f")
 *     .excludeDatasetIds(List.of("ds_c41d07ab9e5f2638"))
 *     .param("rsiPeriod", ParamAxis.range(7, 28, 1))
 *     .param("useTrendFilter", ParamAxis.of(true, false))
 *     .objective(SweepObjective.SHARPE)
 *     .seed(487221L)
 *     .build();
 * }</pre>
 *
 * <p>Or the datasets themselves, at least two:
 *
 * <pre>{@code
 * SweepGroupRequest request = SweepGroupRequest.builder()
 *     .strategy(source)
 *     .datasetIds(List.of("ds_3f9a1c2e7b0d4a5f", "ds_8e2b4f19c6a03d7e"))
 *     .param("rsiPeriod", ParamAxis.range(7, 28, 1))
 *     .build();
 * }</pre>
 *
 * <p>A group has no {@code exchangeId}, {@code instrument}, {@code from} or {@code to}: its data is
 * the caller's datasets, each over its whole current version. Set {@code offset} or {@code offsets} and an optional
 * {@code attachDelay} for every dataset. Use a single-dataset {@link SweepRequest} to supply
 * walk-forward validation or {@code attachContext}.
 *
 * <p>A submit without a {@code seed} is given a new one, so it is a new group each time; send the
 * seed that {@link SweepGroup#getAccepted()} reports to repeat it.
 *
 * @param strategy          strategy source code (Java), compiled once and reused by every trial of
 *                          every dataset
 * @param collectionId      run the datasets of this collection that have not been deleted; mutually
 *                          exclusive with {@code datasetIds}. A collection that does not exist or is
 *                          not the caller's is answered with {@code 404}
 * @param excludeDatasetIds datasets of the collection to leave out; never {@code null}, and empty
 *                          when none is left out. Only with {@code collectionId}. An id that is not
 *                          in the collection is answered with {@code 400}, so a typo is not taken
 *                          for an exclusion
 * @param datasetIds        the datasets to run, one by one, at least two; never {@code null}, and
 *                          empty when {@code collectionId} names them. Mutually exclusive with
 *                          {@code collectionId}
 * @param params            the grid: one {@link ParamAxis} per strategy property to vary, the same
 *                          for every dataset. At least one
 * @param sampler           how the grid becomes the list of vectors actually run; {@code null} keeps
 *                          the platform default (the full cross product)
 * @param samples           how many vectors to draw for {@link SweepSampler#RANDOM} and
 *                          {@link SweepSampler#LHS}; ignored by {@link SweepSampler#GRID}
 * @param seed              reproducibility seed, shared by every dataset. {@code null} lets the
 *                          platform generate one and report it on
 *                          {@link SweepGroup#getAccepted()}
 * @param objective         the metric each dataset's own sweep optimizes and ranks by; {@code null}
 *                          keeps the platform default. It does not order the group's leaderboard,
 *                          which {@link SweepGroupRank} does
 * @param equityCurve       which trials retain curves in the sweep of each dataset, chosen by that
 *                          dataset's own ranking under {@code objective}; {@code null} keeps the
 *                          platform defaults
 * @param baseConfig        execution configuration shared by every trial of every dataset, including
 *                          the emulator; {@code null} keeps the platform defaults
 * @param type              the kind of data the strategy reads, {@link DataSourceType#TICKER}
 *                          (trades) or {@link DataSourceType#KLINE} (candles); {@code null} means
 *                          {@code TICKER}. A kline group needs every dataset to hold candles, while
 *                          a ticker group takes either
 * @param offset            attach every trial of every dataset late: a duration from the first data
 *                          point of that dataset, or an ISO-8601 date-time, the same instant for all.
 *                          An attach outside the data of any dataset is answered with {@code 400}
 * @param attachDelay       duration added to each offset; the platform defaults to zero
 * @param offsets           two to sixteen attachment offsets for every dataset, exclusive with {@code offset}
 */
public record SweepGroupRequest(
        String strategy,
        String collectionId,
        List<String> excludeDatasetIds,
        List<String> datasetIds,
        Map<String, ParamAxis> params,
        SweepSampler sampler,
        Integer samples,
        Long seed,
        SweepObjective objective,
        EquityCurveRequest equityCurve,
        SweepBaseConfig baseConfig,
        DataSourceType type,
        String offset,
        String attachDelay,
        List<String> offsets
) {
    /** Build a group with the single attachment offset supported by earlier SDK versions. */
    public SweepGroupRequest(String strategy, String collectionId, List<String> excludeDatasetIds,
                             List<String> datasetIds, Map<String, ParamAxis> params, SweepSampler sampler,
                             Integer samples, Long seed, SweepObjective objective, EquityCurveRequest equityCurve,
                             SweepBaseConfig baseConfig, DataSourceType type, String offset, String attachDelay) {
        this(strategy, collectionId, excludeDatasetIds, datasetIds, params, sampler, samples, seed,
                objective, equityCurve, baseConfig, type, offset, attachDelay, null);
    }

    /**
     * @throws NullPointerException     when {@code strategy} or {@code params} is missing
     * @throws IllegalArgumentException when the datasets are not named in exactly one way, when
     *                                  {@code excludeDatasetIds} is set without
     *                                  {@code collectionId}, when {@code datasetIds} holds fewer than
     *                                  two datasets, or when the grid is empty
     */
    public SweepGroupRequest {
        Objects.requireNonNull(strategy, "strategy");
        excludeDatasetIds = excludeDatasetIds == null ? List.of() : List.copyOf(excludeDatasetIds);
        datasetIds = datasetIds == null ? List.of() : List.copyOf(datasetIds);
        if (collectionId != null && !datasetIds.isEmpty()) {
            throw new IllegalArgumentException("collectionId and datasetIds are mutually exclusive");
        }
        if (collectionId == null && datasetIds.isEmpty()) {
            throw new IllegalArgumentException("name the datasets with collectionId or datasetIds");
        }
        if (collectionId == null && !excludeDatasetIds.isEmpty()) {
            throw new IllegalArgumentException("excludeDatasetIds requires collectionId");
        }
        if (collectionId == null && datasetIds.size() < 2) {
            throw new IllegalArgumentException("datasetIds must hold at least 2 datasets");
        }
        Objects.requireNonNull(params, "params");
        if (params.isEmpty()) {
            throw new IllegalArgumentException("params must hold at least one axis");
        }
        params = Map.copyOf(params);
        type = type == null ? DataSourceType.TICKER : type;
        offsets = offsets == null ? null : List.copyOf(offsets);
        if (offsets != null && (offset != null || offsets.size() < 2 || offsets.size() > 16)) {
            throw new IllegalArgumentException("Use two to sixteen offsets without offset");
        }
    }

    /**
     * Start building a request.
     *
     * @return a fresh builder
     */
    public static Builder builder() { return new Builder(); }

    /** Fluent builder for {@link SweepGroupRequest}. */
    public static final class Builder {
        private String strategy;
        private String collectionId;
        private List<String> excludeDatasetIds;
        private List<String> datasetIds;
        private final Map<String, ParamAxis> params = new LinkedHashMap<>();
        private SweepSampler sampler;
        private Integer samples;
        private Long seed;
        private SweepObjective objective;
        private EquityCurveRequest equityCurve;
        private SweepBaseConfig baseConfig;
        private DataSourceType type;
        private String offset;
        private String attachDelay;
        private List<String> offsets;

        /**
         * @param strategy strategy source code (Java)
         * @return this builder
         */
        public Builder strategy(String strategy) { this.strategy = strategy; return this; }

        /**
         * @param collectionId run the datasets of this collection that have not been deleted;
         *                     mutually exclusive with {@code datasetIds}
         * @return this builder
         */
        public Builder collectionId(String collectionId) { this.collectionId = collectionId; return this; }

        /**
         * @param excludeDatasetIds datasets of the collection to leave out; only valid alongside
         *                          {@code collectionId}
         * @return this builder
         */
        public Builder excludeDatasetIds(List<String> excludeDatasetIds) {
            this.excludeDatasetIds = excludeDatasetIds;
            return this;
        }

        /**
         * @param datasetIds the datasets to run, at least two; mutually exclusive with
         *                   {@code collectionId}
         * @return this builder
         */
        public Builder datasetIds(List<String> datasetIds) { this.datasetIds = datasetIds; return this; }

        /**
         * Add one axis to the grid. Calling this twice with the same name
         * replaces the earlier axis.
         *
         * <p>The {@code name} must be the strategy property's
         * {@code @StrategyProperty(name = "...")} annotation value (e.g.
         * {@code "rsi.period"}), NOT the Java field name. Using the field name
         * is silently ignored by the platform and every trial runs with the default.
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
         * @param seed reproducibility seed, shared by every dataset; omit to let the platform pick
         *             and report one
         * @return this builder
         */
        public Builder seed(long seed) { this.seed = seed; return this; }

        /**
         * @param objective the metric each dataset's own sweep optimizes
         * @return this builder
         */
        public Builder objective(SweepObjective objective) { this.objective = objective; return this; }

        /**
         * @param equityCurve retention and default transform for trial curves in each dataset's sweep
         * @return this builder
         */
        public Builder equityCurve(EquityCurveRequest equityCurve) { this.equityCurve = equityCurve; return this; }

        /**
         * @param baseConfig execution configuration shared by every trial, including the emulator
         * @return this builder
         */
        public Builder baseConfig(SweepBaseConfig baseConfig) { this.baseConfig = baseConfig; return this; }

        /**
         * @param type the kind of data the strategy reads: {@code TICKER} (the default) or {@code KLINE}
         * @return this builder
         */
        public Builder type(DataSourceType type) { this.type = type; return this; }

        /**
         * @param offset attach late: a duration from the first data point of each dataset, or an
         *               ISO-8601 date-time
         * @return this builder
         */
        public Builder offset(String offset) { this.offset = offset; return this; }

        /**
         * @param attachDelay duration added to the offset; the platform defaults to zero
         * @return this builder
         */
        public Builder attachDelay(String attachDelay) { this.attachDelay = attachDelay; return this; }

        /**
         * @param offsets attachment offsets applied to every dataset, exclusive with {@code offset}
         * @return this builder
         */
        public Builder offsets(List<String> offsets) { this.offsets = offsets; return this; }

        /**
         * Build the request.
         *
         * @return the immutable request
         */
        public SweepGroupRequest build() {
            return new SweepGroupRequest(
                    strategy, collectionId, excludeDatasetIds, datasetIds,
                    params, sampler, samples, seed, objective, equityCurve, baseConfig,
                    type, offset, attachDelay, offsets);
        }
    }
}
