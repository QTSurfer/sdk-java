package com.qtsurfer.api.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qtsurfer.api.client.model.DataSourceType;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSPreparationError;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The cadence of a backtest and of a sweep: what is asked of the prepare, and what the prepare
 * answered. All HTTP traffic is served by a local {@link HttpServer} on a free port, so no live
 * network calls are made.
 */
class CadenceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String COMPILE_BODY = "{\"strategyId\":\"strategy-abc\"}";
    private static final String PREPARE_DONE =
            "{\"contextId\":\"ctx-1\",\"status\":\"Completed\",\"size\":10,\"completed\":10}";
    private static final String BACKTEST_DONE = """
            {"state":{"status":"Completed","size":10,"completed":10},\
            "results":{"instrument":"BTC/USDT","strategyId":"strategy-abc","pnlTotal":42.5}}""";
    private static final String SWEEP_ACCEPTED = """
            {"sweepId":"swp-1","requestId":"prep-1","totalRuns":4,"shards":1,"seed":7,"queued":true}""";
    private static final String SWEEP_DONE = """
            {"sweepId":"swp-1","status":"COMPLETED","objective":"sharpe","order":"ranked",\
            "ranking":"plateau","leaderboardSize":0,"truncated":false,"leaderboard":[]}""";

    private HttpServer server;
    private QTSurfer qts;

    private final List<Recorded> recorded = new CopyOnWriteArrayList<>();
    private final AtomicReference<Integer> prepareStatus = new AtomicReference<>(202);
    private final AtomicReference<String> prepareAccepted =
            new AtomicReference<>("{\"jobId\":\"prep-1\",\"cadence\":\"3m\"}");

    /** One recorded HTTP call: enough to assert on the route and on what was sent. */
    private record Recorded(String method, String path, String body) {}

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            recorded.add(new Recorded(method, path, body));
            respond(exchange, method, path);
        });
        server.start();
        qts = QTSurfer.builder()
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                .token("test-token")
                .build();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void respond(HttpExchange exchange, String method, String path) throws IOException {
        int status = 200;
        String body;
        if (path.endsWith("/strategy")) {
            body = COMPILE_BODY;
        } else if ("POST".equals(method) && path.endsWith("/prepare")) {
            status = prepareStatus.get();
            body = prepareAccepted.get();
        } else if ("POST".equals(method) && path.endsWith("/execute")) {
            status = 202;
            body = "{\"jobId\":\"exec-1\"}";
        } else if ("POST".equals(method)) {
            status = 202;
            body = SWEEP_ACCEPTED;
        } else if (path.contains("/prepare/")) {
            body = PREPARE_DONE;
        } else if (path.contains("/executeSweep/")) {
            body = SWEEP_DONE;
        } else {
            body = BACKTEST_DONE;
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private Recorded call(String method, String pathSuffix) {
        return recorded.stream()
                .filter(r -> r.method().equals(method) && r.path().endsWith(pathSuffix))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "no " + method + " ending in " + pathSuffix + " in " + recorded));
    }

    private JsonNode prepareBody() throws IOException {
        return MAPPER.readTree(call("POST", "/prepare").body());
    }

    private static BacktestRequest.Builder backtest() {
        return BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-01-01T00:00:00Z")
                .to("2026-01-02T00:00:00Z");
    }

    private static BacktestOptions fastBacktest() {
        return BacktestOptions.builder()
                .pollInterval(Duration.ofMillis(5))
                .maxPollInterval(Duration.ofMillis(10))
                .build();
    }

    private static SweepRequest.Builder sweep() {
        return SweepRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-01-01T00:00:00Z")
                .to("2026-02-01T00:00:00Z")
                .param("rsiPeriod", ParamAxis.range(7, 28, 1));
    }

    private static SweepOptions fastSweep() {
        return SweepOptions.builder()
                .pollInterval(Duration.ofMillis(5))
                .maxPollInterval(Duration.ofMillis(10))
                .build();
    }

    // ---- a backtest ----

    @Test
    void aBacktestSendsItsCadenceWithThePrepare() throws Exception {
        qts.executeBacktest(backtest().cadence("1h").build(), fastBacktest()).get(10, TimeUnit.SECONDS);

        JsonNode body = prepareBody();
        assertEquals("1h", body.get("cadence").asText());
        assertEquals("BTC/USDT", body.get("instrument").asText());
    }

    /** A request that names no cadence is the request it was before the field existed: the body has none. */
    @Test
    void aBacktestSendsNoCadenceUnlessAsked() throws Exception {
        qts.executeBacktest(backtest().build(), fastBacktest()).get(10, TimeUnit.SECONDS);

        assertFalse(prepareBody().has("cadence"), "unexpected body: " + prepareBody());
    }

    /** Candles are where the bar width matters most, and they are prepared on their own route. */
    @Test
    void aKlineBacktestSendsItsCadenceOnTheKlineRoute() throws Exception {
        qts.executeBacktest(backtest().type(DataSourceType.KLINE).cadence("5m").build(), fastBacktest())
                .get(10, TimeUnit.SECONDS);

        assertEquals("/backtest/binance/kline/prepare", call("POST", "/prepare").path());
        assertEquals("5m", prepareBody().get("cadence").asText());
    }

    /** With no cadence asked, the plan's default is what the prepare reports, and the handle says it. */
    @Test
    void theBacktestHandleReportsTheCadenceThePrepareAnswered() throws Exception {
        BacktestRequest request = backtest().build();

        Strategy strategy = qts.compile(request).get(10, TimeUnit.SECONDS);
        Backtest backtest = strategy.executeBacktest(request, fastBacktest()).get(10, TimeUnit.SECONDS);
        backtest.await().get(10, TimeUnit.SECONDS);

        assertEquals("3m", backtest.cadence());
    }

    @Test
    void theBacktestHandleReportsTheCadenceThatWasAskedFor() throws Exception {
        prepareAccepted.set("{\"jobId\":\"prep-1\",\"cadence\":\"1h\"}");
        BacktestRequest request = backtest().cadence("1h").build();

        Backtest backtest = qts.compile(request).get(10, TimeUnit.SECONDS)
                .executeBacktest(request, fastBacktest()).get(10, TimeUnit.SECONDS);

        assertEquals("1h", backtest.cadence());
        backtest.await().get(10, TimeUnit.SECONDS);
    }

    /** An answer without the cadence leaves the handle with none, and the run is not refused for it. */
    @Test
    void theBacktestHandleHasNoCadenceWhenThePrepareAnsweredNone() throws Exception {
        prepareAccepted.set("{\"jobId\":\"prep-1\"}");
        BacktestRequest request = backtest().build();

        Backtest backtest = qts.compile(request).get(10, TimeUnit.SECONDS)
                .executeBacktest(request, fastBacktest()).get(10, TimeUnit.SECONDS);

        assertNull(backtest.cadence());
        backtest.await().get(10, TimeUnit.SECONDS);
    }

    /** A cadence outside the plan is refused by the platform, and it reaches the caller as it was. */
    @Test
    void aCadenceOutsideThePlanSurfacesAsThePlatformRefusedIt() {
        prepareStatus.set(402);
        prepareAccepted.set("""
                {"code":402,"message":"cadence 1s is not included in your plan (free); it includes 3m, 5m",\
                "retryable":false,"upgradeUrl":"https://example.com/upgrade"}""");

        ExecutionException ex = assertThrows(ExecutionException.class, () ->
                qts.executeBacktest(backtest().cadence("1s").build(), fastBacktest()).get(10, TimeUnit.SECONDS));

        QTSError error = assertInstanceOf(QTSPreparationError.class, ex.getCause());
        assertEquals(402, error.getStatusCode().orElse(-1));
        assertTrue(error.getPlanRequiredError().isPresent());
        assertTrue(error.getMessage().contains("cadence 1s is not included"));
    }

    // ---- a sweep ----

    @Test
    void aSweepSendsItsCadenceWithThePrepare() throws Exception {
        qts.sweep(sweep().cadence("15m").build(), fastSweep()).get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        assertEquals("15m", prepareBody().get("cadence").asText());
    }

    @Test
    void aSweepSendsNoCadenceUnlessAsked() throws Exception {
        qts.sweep(sweep().build(), fastSweep()).get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        assertFalse(prepareBody().has("cadence"), "unexpected body: " + prepareBody());
    }

    @Test
    void theSweepHandleReportsTheCadenceThePrepareAnswered() throws Exception {
        Sweep defaulted = qts.sweep(sweep().build(), fastSweep()).get(10, TimeUnit.SECONDS);
        defaulted.await().get(10, TimeUnit.SECONDS);
        assertEquals("3m", defaulted.getCadence());

        prepareAccepted.set("{\"jobId\":\"prep-1\",\"cadence\":\"15m\"}");
        Sweep named = qts.sweep(sweep().cadence("15m").build(), fastSweep()).get(10, TimeUnit.SECONDS);
        named.await().get(10, TimeUnit.SECONDS);
        assertEquals("15m", named.getCadence());
    }

    @Test
    void theSweepHandleHasNoCadenceWhenThePrepareAnsweredNone() throws Exception {
        prepareAccepted.set("{\"jobId\":\"prep-1\"}");

        Sweep sweep = qts.sweep(sweep().build(), fastSweep()).get(10, TimeUnit.SECONDS);

        assertNull(sweep.getCadence());
        sweep.await().get(10, TimeUnit.SECONDS);
    }
}
