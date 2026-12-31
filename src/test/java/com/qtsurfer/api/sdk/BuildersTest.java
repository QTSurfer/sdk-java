package com.qtsurfer.api.sdk;

import org.junit.jupiter.api.Test;
import com.qtsurfer.api.client.model.InitialFunding;
import com.qtsurfer.api.client.model.SweepBaseConfig;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildersTest {

    @Test
    void backtestRequestBuilderPopulatesAllFields() {
        BacktestRequest r = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .storeSignals(true)
                .build();

        assertEquals("class S {}", r.strategy());
        assertEquals("binance", r.exchangeId());
        assertEquals("BTC/USDT", r.instrument());
        assertEquals("2026-04-13T00:00:00Z", r.from());
        assertEquals("2026-04-14T00:00:00Z", r.to());
        assertEquals(Boolean.TRUE, r.storeSignals());
    }

    @Test
    void liveCommandBuilderKeepsArbitraryPropertiesAndRequiresCommand() {
        var request = LiveCommandRequestBuilder.builder()
                .command("rebalance")
                .property("targetWeight", 0.25)
                .properties(Map.of("enabled", true))
                .build();

        assertEquals("rebalance", request.getCommand());
        assertEquals(Map.of("targetWeight", 0.25, "enabled", true), request.getProperties());
        assertThrows(NullPointerException.class, () -> LiveCommandRequestBuilder.builder().build());
    }

    @Test
    void backtestRequestRejectsNullRequiredFields() {
        assertThrows(NullPointerException.class,
                () -> new BacktestRequest(null, "binance", "BTC/USDT", "2026-01-01", "2026-01-02", null, null, null));
        assertThrows(NullPointerException.class,
                () -> new BacktestRequest("s", null, "BTC/USDT", "2026-01-01", "2026-01-02", null, null, null));
    }

    @Test
    void backtestRequestBuildsFromDatasetIdAlone() {
        BacktestRequest r = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("user")
                .datasetId("ds_x")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .build();

        assertNull(r.instrument());
        assertEquals("ds_x", r.datasetId());
        assertNull(r.datasetVersionId());
    }

    @Test
    void backtestRequestRejectsBothInstrumentAndDatasetId() {
        assertThrows(IllegalArgumentException.class, () -> BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .datasetId("ds_x")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .build());
    }

    @Test
    void backtestRequestRejectsNeitherInstrumentNorDatasetId() {
        assertTrue(assertThrows(NullPointerException.class, () -> BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .build()
        ).getMessage().contains("instrument"));
    }

    @Test
    void backtestRequestRejectsDatasetVersionIdWithoutDatasetId() {
        assertThrows(IllegalArgumentException.class, () -> BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .datasetVersionId("dsv_x")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .build());
    }

    @Test
    void backtestRequestKeepsScalarParamsImmutable() {
        BacktestRequest request = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .params(Map.of("ema.fast", 9, "enabled", true, "label", "fast"))
                .build();

        assertEquals(Map.of("ema.fast", 9, "enabled", true, "label", "fast"), request.params());
        assertThrows(UnsupportedOperationException.class, () -> request.params().put("other", 1));
    }

    @Test
    void backtestRequestKeepsThePreParamsConstructor() {
        BacktestRequest request = new BacktestRequest("class S {}", "binance", "BTC/USDT",
                "2026-04-13T00:00:00Z", "2026-04-14T00:00:00Z", null, null, null,
                new com.qtsurfer.api.client.model.EquityCurveOptions());

        assertTrue(request.params().isEmpty());
    }

    @Test
    void backtestRequestBuilderAcceptsBaseConfig() {
        SweepBaseConfig baseConfig = new SweepBaseConfig().initialFunding(InitialFunding.of(250));
        BacktestRequest request = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .baseConfig(baseConfig)
                .build();

        assertEquals(baseConfig, request.baseConfig());
    }

    @Test
    void backtestRequestCarriesAttachContextAsImmutableText() {
        BacktestRequest request = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .attachContext("risk.score", "72")
                .attachContext("risk.source", "provider")
                .build();

        assertEquals(Map.of("risk.score", "72", "risk.source", "provider"), request.attachContext());
        assertThrows(UnsupportedOperationException.class, () -> request.attachContext().put("other", "1"));
    }

    @Test
    void backtestRequestAttachContextMapReplacesTheEntriesAndTheSameKeyReplacesItsValue() {
        BacktestRequest request = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .attachContext("risk.score", "72")
                .attachContext(Map.of("risk.band", "high"))
                .attachContext("risk.band", "low")
                .build();

        assertEquals(Map.of("risk.band", "low"), request.attachContext());
    }

    @Test
    void backtestRequestWithoutAttachContextGivesTheStrategyNone() {
        BacktestRequest built = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .build();
        // The record as it was before attachContext: same fields, same arity.
        BacktestRequest legacy = new BacktestRequest("class S {}", "binance", "BTC/USDT",
                "2026-04-13T00:00:00Z", "2026-04-14T00:00:00Z", null, null, null, null, null, Map.of(),
                null, "1m", "5s");

        assertTrue(built.attachContext().isEmpty());
        assertTrue(legacy.attachContext().isEmpty());
        assertEquals("1m", legacy.offset());
        assertEquals("5s", legacy.attachDelay());
    }

    @Test
    void backtestRequestRejectsANullAttachContextEntry() {
        BacktestRequest.Builder builder = BacktestRequest.builder();

        assertThrows(NullPointerException.class, () -> builder.attachContext("risk.score", null));
        assertThrows(NullPointerException.class, () -> builder.attachContext(null, "72"));
        assertThrows(NullPointerException.class, () -> builder.attachContext((Map<String, String>) null));
    }

    @Test
    void sweepRequestCarriesAttachContextAsImmutableText() {
        SweepRequest request = SweepRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-01-01T00:00:00Z")
                .to("2026-02-01T00:00:00Z")
                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                .attachContext("risk.score", "72")
                .attachContext(Map.of("risk.band", "high"))
                .build();

        assertEquals(Map.of("risk.band", "high"), request.attachContext());
        assertThrows(UnsupportedOperationException.class, () -> request.attachContext().put("other", "1"));
    }

    @Test
    void sweepRequestWithoutAttachContextGivesTheStrategiesNone() {
        SweepRequest built = SweepRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-01-01T00:00:00Z")
                .to("2026-02-01T00:00:00Z")
                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                .build();
        // The record as it was before attachContext: same fields, same arity.
        SweepRequest legacy = new SweepRequest("class S {}", "binance", "BTC/USDT",
                "2026-01-01T00:00:00Z", "2026-02-01T00:00:00Z",
                Map.of("rsiPeriod", ParamAxis.range(7, 28, 1)),
                null, null, null, null, null, null, null, null, null, null, null, "1m", null, "5s");

        assertTrue(built.attachContext().isEmpty());
        assertTrue(legacy.attachContext().isEmpty());
        assertEquals("1m", legacy.offset());
        assertEquals("5s", legacy.attachDelay());
    }

    @Test
    void backtestRequestCarriesTheCadenceItIsGiven() {
        BacktestRequest request = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .cadence("15m")
                .build();

        assertEquals("15m", request.cadence());
    }

    @Test
    void backtestRequestWithoutACadenceNamesNone() {
        BacktestRequest built = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z")
                .build();
        // The record as it was before cadence: same fields, same arity.
        BacktestRequest legacy = new BacktestRequest("class S {}", "binance", "BTC/USDT",
                "2026-04-13T00:00:00Z", "2026-04-14T00:00:00Z", null, null, null, null, null, Map.of(),
                null, "1m", "5s", Map.of("risk.score", "72"));

        assertNull(built.cadence());
        assertNull(legacy.cadence());
        assertEquals("1m", legacy.offset());
        assertEquals(Map.of("risk.score", "72"), legacy.attachContext());
    }

    @Test
    void sweepRequestCarriesTheCadenceItIsGiven() {
        SweepRequest request = SweepRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-01-01T00:00:00Z")
                .to("2026-02-01T00:00:00Z")
                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                .cadence("1h")
                .build();

        assertEquals("1h", request.cadence());
    }

    @Test
    void sweepRequestWithoutACadenceNamesNone() {
        SweepRequest built = SweepRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-01-01T00:00:00Z")
                .to("2026-02-01T00:00:00Z")
                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                .build();
        // The record as it was before cadence: same fields, same arity.
        SweepRequest legacy = new SweepRequest("class S {}", "binance", "BTC/USDT",
                "2026-01-01T00:00:00Z", "2026-02-01T00:00:00Z",
                Map.of("rsiPeriod", ParamAxis.range(7, 28, 1)),
                null, null, null, null, null, null, null, null, null, null, null, "1m", null, "5s",
                Map.of("risk.score", "72"));

        assertNull(built.cadence());
        assertNull(legacy.cadence());
        assertEquals("1m", legacy.offset());
        assertEquals(Map.of("risk.score", "72"), legacy.attachContext());
    }

    /** A blank cadence is a slip, not a request for the default: the default is leaving it out. */
    @Test
    void aBlankCadenceIsRefused() {
        BacktestRequest.Builder backtest = BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-04-13T00:00:00Z")
                .to("2026-04-14T00:00:00Z");
        SweepRequest.Builder sweep = SweepRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-01-01T00:00:00Z")
                .to("2026-02-01T00:00:00Z")
                .param("rsiPeriod", ParamAxis.range(7, 28, 1));

        assertThrows(IllegalArgumentException.class, () -> backtest.cadence("").build());
        assertThrows(IllegalArgumentException.class, () -> backtest.cadence("  ").build());
        assertThrows(IllegalArgumentException.class, () -> sweep.cadence("").build());
        assertThrows(IllegalArgumentException.class, () -> sweep.cadence(" ").build());
    }

    @Test
    void backtestOptionsDefaultsHaveSaneValues() {
        BacktestOptions opts = BacktestOptions.defaults();
        assertEquals(BacktestOptions.DEFAULT_POLL_INTERVAL, opts.pollInterval());
        assertEquals(BacktestOptions.DEFAULT_MAX_POLL_INTERVAL, opts.maxPollInterval());
        assertNull(opts.onProgress());
        assertNull(opts.timeout());
    }

    @Test
    void backtestOptionsBuilderOverrides() {
        BacktestOptions opts = BacktestOptions.builder()
                .pollInterval(Duration.ofMillis(100))
                .maxPollInterval(Duration.ofSeconds(2))
                .timeout(Duration.ofMinutes(5))
                .onProgress(p -> {})
                .build();

        assertEquals(Duration.ofMillis(100), opts.pollInterval());
        assertEquals(Duration.ofSeconds(2), opts.maxPollInterval());
        assertEquals(Duration.ofMinutes(5), opts.timeout());
        assertNotNull(opts.onProgress());
    }

    @Test
    void backtestOptionsFallsBackToDefaultsWhenNullPassed() {
        BacktestOptions opts = new BacktestOptions(null, null, null, null);
        assertEquals(BacktestOptions.DEFAULT_POLL_INTERVAL, opts.pollInterval());
        assertEquals(BacktestOptions.DEFAULT_MAX_POLL_INTERVAL, opts.maxPollInterval());
    }

    @Test
    void qtsurferOptionsBuilderAcceptsStringBaseUrl() {
        QTSurferOptions opts = QTSurferOptions.builder()
                .baseUrl("https://api.qtsurfer.net/v1")
                .token("t")
                .build();
        assertEquals("https://api.qtsurfer.net/v1", opts.baseUrl().toString());
        assertEquals("t", opts.token());
        assertNull(opts.httpClient());
    }

    @Test
    void qtsurferOptionsRejectsNullBaseUrl() {
        assertTrue(assertThrows(NullPointerException.class,
                () -> new QTSurferOptions(null, "t", null, null)
        ).getMessage().contains("baseUrl"));
    }
}
