package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.ExecuteSweepGroupResult;
import com.qtsurfer.api.client.model.ExecuteSweepResult;
import com.qtsurfer.api.client.model.ResultMap;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSExecutionError;
import com.qtsurfer.api.sdk.errors.QTSPreparationError;
import com.qtsurfer.api.sdk.errors.QTSTimeoutError;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A {@code 429} while polling is a request to read again later, not the end of the flow. Each of
 * the four polls (the prepare status, a backtest, a sweep and a sweep group) is driven through the
 * public API against a local {@link HttpServer}; the answers that are not {@code 429} are the ones
 * of a job that finishes at once. No live network calls.
 */
class PollRateLimitTest {

    private static final String COMPILE_BODY = "{\"strategyId\":\"strategy-abc\"}";
    private static final String PREPARE_ACCEPTED = "{\"jobId\":\"prep-1\",\"cadence\":\"3m\"}";
    private static final String PREPARE_DONE =
            "{\"contextId\":\"ctx-1\",\"status\":\"Completed\",\"size\":10,\"completed\":10}";
    private static final String EXECUTE_ACCEPTED = "{\"jobId\":\"exec-1\"}";
    private static final String BACKTEST_RUNNING =
            "{\"state\":{\"status\":\"Started\",\"size\":10,\"completed\":5}}";
    private static final String BACKTEST_DONE = """
            {"state":{"status":"Completed","size":10,"completed":10},\
            "results":{"instrument":"BTC/USDT","strategyId":"strategy-abc","pnlTotal":42.5}}""";
    private static final String SWEEP_ACCEPTED = """
            {"sweepId":"swp-1","requestId":"prep-1","totalRuns":4,"shards":1,"seed":7,"queued":true}""";
    private static final String SWEEP_DONE = """
            {"sweepId":"swp-1","status":"COMPLETED","objective":"sharpe","order":"ranked",\
            "ranking":"plateau","leaderboardSize":0,"truncated":false,"leaderboard":[]}""";
    private static final String GROUP_ACCEPTED = """
            {"groupId":"grp-1","queued":true,"datasets":[],"gridSize":4,"totalRuns":8,"seed":7}""";
    private static final String GROUP_DONE = """
            {"groupId":"grp-1","status":"COMPLETED","rank":"winRate","datasets":[],\
            "leaderboardSize":0,"truncated":false,"leaderboard":[]}""";
    private static final String PLAN_LIMIT = """
            {"code":429,"message":"Your plan allows 1 running sweep","reason":"PLAN_LIMIT","retryable":false}""";

    private HttpServer server;
    private QTSurfer qts;

    private final List<Recorded> recorded = new CopyOnWriteArrayList<>();
    private final Deque<Response> prepareReads = new ConcurrentLinkedDeque<>();
    private final Deque<Response> backtestReads = new ConcurrentLinkedDeque<>();
    private final Deque<Response> sweepReads = new ConcurrentLinkedDeque<>();
    private final Deque<Response> groupReads = new ConcurrentLinkedDeque<>();
    private final AtomicReference<Response> prepareSubmit =
            new AtomicReference<>(new Response(202, PREPARE_ACCEPTED));

    /** One recorded HTTP call: enough to assert on the route. */
    private record Recorded(String method, String path) {}

    private record Response(int status, String body, Map<String, String> headers) {
        Response(int status, String body) {
            this(status, body, Map.of());
        }
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            exchange.getRequestBody().readAllBytes();
            recorded.add(new Recorded(method, path));
            respond(exchange, route(method, path));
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

    /** The reads answer from their queue first, and with the finished job once it runs out. */
    private Response route(String method, String path) {
        if (path.endsWith("/strategy")) return new Response(200, COMPILE_BODY);
        if ("POST".equals(method)) {
            if (path.endsWith("/prepare")) return prepareSubmit.get();
            if (path.endsWith("/execute")) return new Response(202, EXECUTE_ACCEPTED);
            if (path.endsWith("/executeSweepGroup")) return new Response(202, GROUP_ACCEPTED);
            return new Response(202, SWEEP_ACCEPTED);
        }
        if (path.contains("/prepare/")) return next(prepareReads, PREPARE_DONE);
        if (path.contains("/executeSweepGroup/")) return next(groupReads, GROUP_DONE);
        if (path.contains("/executeSweep/")) return next(sweepReads, SWEEP_DONE);
        return next(backtestReads, BACKTEST_DONE);
    }

    private static Response next(Deque<Response> queue, String whenEmpty) {
        Response scripted = queue.poll();
        return scripted != null ? scripted : new Response(200, whenEmpty);
    }

    private static void respond(HttpExchange exchange, Response response) throws IOException {
        byte[] bytes = response.body().getBytes(StandardCharsets.UTF_8);
        Headers out = exchange.getResponseHeaders();
        if (!response.headers().containsKey("Content-Type")) out.add("Content-Type", "application/json");
        response.headers().forEach(out::add);
        exchange.sendResponseHeaders(response.status(), bytes.length == 0 ? -1 : bytes.length);
        try (var os = exchange.getResponseBody()) {
            if (bytes.length > 0) os.write(bytes);
        }
    }

    /** What a gateway in front of the platform sends: a page, and a {@code Retry-After} only if it is told to. */
    private static Response tooMany(String retryAfter) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "text/html");
        if (retryAfter != null) headers.put("Retry-After", retryAfter);
        return new Response(429, "<html><body><h1>429 Too Many Requests</h1></body></html>", headers);
    }

    private long calls(String method, String pathSuffix) {
        return recorded.stream()
                .filter(r -> r.method().equals(method) && r.path().endsWith(pathSuffix))
                .count();
    }

    private static BacktestRequest backtest() {
        return BacktestRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-01-01T00:00:00Z")
                .to("2026-01-02T00:00:00Z")
                .build();
    }

    private static BacktestOptions.Builder fastBacktest() {
        return BacktestOptions.builder()
                .pollInterval(Duration.ofMillis(5))
                .maxPollInterval(Duration.ofMillis(10));
    }

    private static SweepRequest sweepRequest() {
        return SweepRequest.builder()
                .strategy("class S {}")
                .exchangeId("binance")
                .instrument("BTC/USDT")
                .from("2026-01-01T00:00:00Z")
                .to("2026-02-01T00:00:00Z")
                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                .build();
    }

    private static SweepOptions.Builder fastSweep() {
        return SweepOptions.builder()
                .pollInterval(Duration.ofMillis(5))
                .maxPollInterval(Duration.ofMillis(10));
    }

    private static SweepGroupRequest groupRequest() {
        return SweepGroupRequest.builder()
                .strategy("class S {}")
                .datasetIds(List.of("ds_a", "ds_b"))
                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                .build();
    }

    private static SweepGroupOptions.Builder fastGroup() {
        return SweepGroupOptions.builder()
                .pollInterval(Duration.ofMillis(5))
                .maxPollInterval(Duration.ofMillis(10));
    }

    // ---- each poll waits a 429 out ----

    @Test
    void aRateLimitedPrepareStatusIsReadAgain() throws Exception {
        prepareReads.add(tooMany("0"));
        prepareReads.add(tooMany("0"));

        ResultMap result = qts.executeBacktest(backtest(), fastBacktest().build()).get(10, TimeUnit.SECONDS);

        assertEquals(42.5, result.getPnlTotal());
        assertEquals(3, calls("GET", "/prepare/prep-1"));
        assertEquals(1, calls("POST", "/prepare"), "a poll that is refused does not submit the prepare again");
    }

    @Test
    void aRateLimitedBacktestReadIsRepeatedAndTheRunStillCompletes() throws Exception {
        backtestReads.add(tooMany("0"));
        backtestReads.add(new Response(200, BACKTEST_RUNNING));
        backtestReads.add(tooMany("0"));

        ResultMap result = qts.executeBacktest(backtest(), fastBacktest().build()).get(10, TimeUnit.SECONDS);

        assertEquals("strategy-abc", result.getStrategyId());
        assertEquals(42.5, result.getPnlTotal());
        assertEquals(4, calls("GET", "/execute/exec-1"));
        assertEquals(1, calls("POST", "/execute"));
    }

    /**
     * A gateway sends no {@code Retry-After} and no JSON: the SDK waits its own first wait, one
     * second, and reads again.
     */
    @Test
    void aRateLimitedSweepReadWithNoRetryAfterAndNoJsonBodyIsWaitedOut() throws Exception {
        sweepReads.add(tooMany(null));

        Sweep sweep = qts.sweep(sweepRequest(), fastSweep().build()).get(10, TimeUnit.SECONDS);
        long started = System.nanoTime();
        ExecuteSweepResult result = sweep.await().get(10, TimeUnit.SECONDS);
        Duration waited = Duration.ofNanos(System.nanoTime() - started);

        assertEquals(ExecuteSweepResult.StatusEnum.COMPLETED, result.getStatus());
        assertEquals(Sweep.State.COMPLETED, sweep.getState());
        assertEquals(2, calls("GET", "/executeSweep/prep-1/swp-1"));
        assertTrue(waited.compareTo(Duration.ofMillis(900)) >= 0, "read again after only " + waited);
    }

    @Test
    void aRateLimitedSweepGroupReadIsRepeated() throws Exception {
        groupReads.add(tooMany("0"));
        groupReads.add(tooMany("0"));

        SweepGroup group = qts.executeSweepGroup(groupRequest(), fastGroup().build()).get(10, TimeUnit.SECONDS);
        ExecuteSweepGroupResult result = group.await().get(10, TimeUnit.SECONDS);

        assertEquals(ExecuteSweepGroupResult.StatusEnum.COMPLETED, result.getStatus());
        assertEquals(SweepGroup.State.COMPLETED, group.getState());
        assertEquals(3, calls("GET", "/executeSweepGroup/grp-1"));
    }

    // ---- what the wait is ----

    /** The header is a floor on the wait: the SDK's own first wait would have been one second. */
    @Test
    void retryAfterIsRespected() throws Exception {
        prepareReads.add(tooMany("2"));

        long started = System.nanoTime();
        qts.executeBacktest(backtest(), fastBacktest().build()).get(10, TimeUnit.SECONDS);
        Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        assertTrue(elapsed.compareTo(Duration.ofMillis(1900)) >= 0, "read again after only " + elapsed);
        assertEquals(2, calls("GET", "/prepare/prep-1"));
    }

    @Test
    void aWaitBeyondTheTimeoutEndsTheStageAtOnceAsATimeout() throws Exception {
        sweepReads.add(tooMany("3600"));

        Sweep sweep = qts.sweep(sweepRequest(), fastSweep().timeout(Duration.ofSeconds(5)).build())
                .get(10, TimeUnit.SECONDS);
        long started = System.nanoTime();
        ExecutionException ex = assertThrows(ExecutionException.class, () -> sweep.await().get(10, TimeUnit.SECONDS));
        Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        QTSTimeoutError timeout = assertInstanceOf(QTSTimeoutError.class, ex.getCause());
        assertEquals(429, timeout.getStatusCode().orElse(-1));
        assertEquals(Sweep.State.FAILED, sweep.getState());
        assertTrue(elapsed.compareTo(Duration.ofSeconds(2)) < 0, "the timeout was not reached at once: " + elapsed);
        assertEquals(1, calls("GET", "/executeSweep/prep-1/swp-1"));
    }

    // ---- what is not waited out ----

    /** A limit of the plan is not cleared by waiting, and the platform's own body says so. */
    @Test
    void aRateLimitTheBodyMarksAsNotRetryableEndsTheSweep() throws Exception {
        sweepReads.add(new Response(429, PLAN_LIMIT));

        Sweep sweep = qts.sweep(sweepRequest(), fastSweep().build()).get(10, TimeUnit.SECONDS);
        ExecutionException ex = assertThrows(ExecutionException.class, () -> sweep.await().get(10, TimeUnit.SECONDS));

        QTSExecutionError error = assertInstanceOf(QTSExecutionError.class, ex.getCause());
        assertEquals(429, error.getStatusCode().orElse(-1));
        assertEquals(Sweep.State.FAILED, sweep.getState());
        assertEquals(1, calls("GET", "/executeSweep/prep-1/swp-1"));
    }

    /** Only the poll waits. A 429 on a submission is the platform refusing work, and the caller is told. */
    @Test
    void aRateLimitedSubmissionIsNotWaitedOut() {
        prepareSubmit.set(tooMany("0"));

        ExecutionException ex = assertThrows(ExecutionException.class,
                () -> qts.executeBacktest(backtest(), fastBacktest().build()).get(10, TimeUnit.SECONDS));

        QTSError error = assertInstanceOf(QTSPreparationError.class, ex.getCause());
        assertEquals(429, error.getStatusCode().orElse(-1));
        assertEquals(1, calls("POST", "/prepare"));
        assertEquals(0, calls("GET", "/prepare/prep-1"));
    }
}
