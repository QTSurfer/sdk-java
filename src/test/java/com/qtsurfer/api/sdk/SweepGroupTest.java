package com.qtsurfer.api.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qtsurfer.api.client.model.DataSourceType;
import com.qtsurfer.api.client.model.ExecuteSweepGroupResult;
import com.qtsurfer.api.client.model.InitialFunding;
import com.qtsurfer.api.client.model.SweepBaseConfig;
import com.qtsurfer.api.client.model.SweepGroupCell;
import com.qtsurfer.api.client.model.SweepGroupVector;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSExecutionError;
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
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the sweep group workflow, its request and the {@link SweepGroup} handle. All HTTP
 * traffic is served by a local {@link HttpServer} on a free port, so no live network calls are made.
 */
class SweepGroupTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String COMPILE_BODY = "{\"strategyId\":\"strategy-abc\"}";

    private static final String BEST_VECTOR = """
            {"rank":1,"gridIx":30,"params":{"rsiPeriod":22,"useTrendFilter":true},"datasets":2,\
            "entries":2,"wins":2,"winRate":1.0,"totalPnlPct":5.5,"aborted":false,\
            "byDataset":[\
            {"datasetId":"ds_a","trades":58,"entered":true,"pnlPct":1.9,"pnl":190.0,"aborted":false},\
            {"datasetId":"ds_b","trades":41,"entered":true,"pnlPct":3.6,"pnl":360.0,"aborted":false}]}""";

    private static final String IDLE_VECTOR = """
            {"rank":2,"gridIx":7,"params":{"rsiPeriod":10,"useTrendFilter":false},"datasets":2,\
            "entries":0,"wins":0,"totalPnlPct":0.0,"aborted":false,\
            "byDataset":[\
            {"datasetId":"ds_a","trades":0,"entered":false,"pnlPct":0.0,"pnl":0.0,"aborted":false},\
            {"datasetId":"ds_b","trades":0,"entered":false,"pnlPct":0.0,"pnl":0.0,"aborted":false}]}""";

    private HttpServer server;
    private QTSurfer qts;

    private final List<Recorded> recorded = new CopyOnWriteArrayList<>();
    private final ConcurrentLinkedDeque<String> results = new ConcurrentLinkedDeque<>();
    private final AtomicReference<String> lastResult = new AtomicReference<>();
    private final AtomicReference<String> acceptedBody = new AtomicReference<>(accepted(true));
    private final AtomicInteger acceptedStatus = new AtomicInteger(202);
    private final AtomicInteger resultStatus = new AtomicInteger(200);
    private final AtomicReference<String> cancelledResult = new AtomicReference<>();
    private final AtomicBoolean cancelRequested = new AtomicBoolean();

    /** One recorded HTTP call: enough to assert on the route and on what was sent. */
    private record Recorded(String method, String path, String query, String body) {}

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            recorded.add(new Recorded(method, path, exchange.getRequestURI().getQuery(), body));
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

    private Response route(String method, String path) {
        if (path.endsWith("/strategy")) return new Response(200, COMPILE_BODY);
        if (path.endsWith("/executeSweepGroup/validate")) {
            return new Response(200, """
                    {"totalRuns":8,"gridSize":2,"datasets":[],"offsets":["1m","3m"],
                     "outOfRange":[{"datasetId":"ds_b","offset":"3m","reason":"outside data"}]}
                    """);
        }
        if (path.endsWith("/backtests")) {
            return new Response(200, """
                    {"backtests":[],"_links":{"next":{"href":"/backtests?cursor=abc%2Bdef"}}}
                    """);
        }
        if ("POST".equals(method)) return new Response(acceptedStatus.get(), acceptedBody.get());
        if ("DELETE".equals(method)) {
            cancelRequested.set(true);
            return new Response(200, "{\"status\":\"cancelling\",\"groupId\":\"grp-1\"}");
        }
        if (cancelRequested.get() && cancelledResult.get() != null) {
            return new Response(200, cancelledResult.get());
        }
        String next = results.poll();
        if (next != null) lastResult.set(next);
        return new Response(resultStatus.get(), Optional.ofNullable(lastResult.get()).orElse("{}"));
    }

    private record Response(int status, String body) {}

    private static void respond(HttpExchange exchange, Response response) throws IOException {
        byte[] bytes = response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(response.status(), bytes.length == 0 ? -1 : bytes.length);
        try (var os = exchange.getResponseBody()) {
            if (bytes.length > 0) os.write(bytes);
        }
    }

    private static SweepGroupOptions.Builder fastOpts() {
        return SweepGroupOptions.builder()
                .pollInterval(Duration.ofMillis(5))
                .maxPollInterval(Duration.ofMillis(10));
    }

    private static SweepGroupRequest.Builder collectionRequest() {
        return SweepGroupRequest.builder()
                .strategy("class S {}")
                .collectionId("dc_1")
                .excludeDatasetIds(List.of("ds_x"))
                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                .param("useTrendFilter", ParamAxis.of(true, false));
    }

    private static SweepGroupRequest.Builder listRequest() {
        return SweepGroupRequest.builder()
                .strategy("class S {}")
                .datasetIds(List.of("ds_a", "ds_b"))
                .param("rsiPeriod", ParamAxis.range(7, 28, 1));
    }

    private Recorded call(String method, String pathSuffix) {
        return recorded.stream()
                .filter(r -> r.method().equals(method) && r.path().endsWith(pathSuffix))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "no " + method + " ending in " + pathSuffix + " in " + recorded));
    }

    private long writeCalls() {
        return recorded.stream().filter(r -> "POST".equals(r.method())).count();
    }

    // ---- submission ----

    /**
     * A collection is named alone: the generated body starts its id lists empty and would send them,
     * and a submit that carries both ways of naming the datasets is refused.
     */
    @Test
    void submitsACollectionWithItsExclusionsAndNoDatasetList() throws Exception {
        results.add(completed());

        qts.executeSweepGroup(collectionRequest()
                        .objective(SweepObjective.SORTINO)
                        .sampler(SweepSampler.LHS)
                        .samples(100)
                        .seed(487221L)
                        .build(),
                fastOpts().build())
                .get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        Recorded submit = call("POST", "/executeSweepGroup");
        assertEquals("/backtest/user/ticker/executeSweepGroup", submit.path());

        JsonNode body = MAPPER.readTree(submit.body());
        assertEquals("strategy-abc", body.get("strategyId").asText());
        assertEquals("dc_1", body.get("collectionId").asText());
        assertEquals(1, body.get("excludeDatasetIds").size());
        assertEquals("ds_x", body.get("excludeDatasetIds").get(0).asText());
        assertFalse(body.has("datasetIds"), "a collection submit must not carry a dataset list: " + submit.body());
        assertFalse(body.has("offset"));
        assertFalse(body.has("attachDelay"));
        assertFalse(body.has("attachContext"), "a group does not take notice data");

        JsonNode sweep = body.get("sweep");
        assertEquals("lhs", sweep.get("sampler").asText());
        assertEquals("sortino", sweep.get("objective").asText());
        assertEquals(100, sweep.get("samples").asInt());
        assertEquals(487221L, sweep.get("seed").asLong());
        assertTrue(submit.body().contains("\"rsiPeriod\":{\"from\":7.0,\"to\":28.0,\"step\":1.0}"),
                "unexpected range encoding in " + submit.body());
        assertTrue(sweep.get("params").get("useTrendFilter").get("values").get(0).asBoolean());
    }

    /** Datasets are named alone: no collection, and no exclusions, which need one. */
    @Test
    void submitsADatasetListWithoutACollectionOrExclusions() throws Exception {
        results.add(completed());

        qts.executeSweepGroup(listRequest().build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        JsonNode body = MAPPER.readTree(call("POST", "/executeSweepGroup").body());
        assertEquals(2, body.get("datasetIds").size());
        assertEquals("ds_a", body.get("datasetIds").get(0).asText());
        assertEquals("ds_b", body.get("datasetIds").get(1).asText());
        assertFalse(body.has("collectionId"));
        assertFalse(body.has("excludeDatasetIds"), "exclusions without a collection are refused");
    }

    @Test
    void sendsTheAttachToEveryDatasetAndTheBaseConfig() throws Exception {
        results.add(completed());

        qts.executeSweepGroup(listRequest()
                        .offset("7m")
                        .attachDelay("5s")
                        .baseConfig(new SweepBaseConfig().initialFunding(InitialFunding.of(250)))
                        .build(),
                fastOpts().build())
                .get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        JsonNode body = MAPPER.readTree(call("POST", "/executeSweepGroup").body());
        assertEquals("7m", body.get("offset").asText());
        assertEquals("5s", body.get("attachDelay").asText());
        assertEquals(250.0, body.get("baseConfig").get("initialFunding").asDouble());
    }

    @Test
    void validatesMultipleOffsetsWithoutSubmitting() throws Exception {
        var request = listRequest().offsets(List.of("1m", "3m"))
                .baseConfig(new SweepBaseConfig().initialFunding(InitialFunding.byCurrency(Map.of("BTC", 2))))
                .build();
        var result = qts.validateSweepGroup(request).get(10, TimeUnit.SECONDS);

        assertEquals(8L, result.getTotalRuns());
        assertEquals("3m", result.getOutOfRange().get(0).getOffset());
        JsonNode body = MAPPER.readTree(call("POST", "/executeSweepGroup/validate").body());
        assertEquals(List.of("1m", "3m"), MAPPER.convertValue(body.get("offsets"), List.class));
        assertEquals(2, body.at("/baseConfig/initialFunding/BTC").asInt());
        assertFalse(recorded.stream().anyMatch(r -> r.path().endsWith("/executeSweepGroup")));
    }

    @Test
    void readsCompositeRankAndSelectedGroupOffset() throws Exception {
        results.add(completed());
        SweepGroup group = qts.executeSweepGroup(listRequest().offsets(List.of("1m", "3m")).build(),
                fastOpts().rankMetrics("totalPnlPct,winRate").build()).get(10, TimeUnit.SECONDS);
        group.await().get(10, TimeUnit.SECONDS);
        assertTrue(call("GET", "/executeSweepGroup/grp-1").query().contains("rank=totalPnlPct,winRate"));
        group.getResult("profitRatio,total", "3m");
        assertTrue(recorded.stream().anyMatch(r -> r.query() != null
                && r.query().contains("rank=profitRatio,total") && r.query().contains("offset=3m")));
    }

    @Test
    void readsHistoryAndCarriesFiltersIntoTheOpaqueContinuation() {
        var query = new BacktestHistoryQuery(null, "strategy-abc", 3, null);
        var next = query.next(qts.getBacktests(query)).orElseThrow();
        assertEquals(new BacktestHistoryQuery(null, "strategy-abc", 3, "abc+def"), next);
        qts.getBacktests(next);
        assertTrue(recorded.stream().anyMatch(r -> r.path().equals("/backtests")
                && r.query().contains("strategyId=strategy-abc") && r.query().contains("limit=3")
                && r.query().contains("cursor=abc+def")));
    }

    /** Nothing is prepared beforehand: the workflow is compile, then submit. */
    @Test
    void compilesThenSubmitsWithNoPrepareStage() throws Exception {
        results.add(completed());
        List<BacktestStage> stages = new CopyOnWriteArrayList<>();

        SweepGroup group = qts.executeSweepGroup(listRequest().build(),
                        fastOpts().onProgress(p -> {
                            if (stages.isEmpty() || stages.get(stages.size() - 1) != p.stage()) {
                                stages.add(p.stage());
                            }
                        }).build())
                .get(10, TimeUnit.SECONDS);
        group.await().get(10, TimeUnit.SECONDS);

        assertEquals(List.of(BacktestStage.COMPILING, BacktestStage.EXECUTING), stages);
        assertTrue(recorded.stream().noneMatch(r -> r.path().contains("/prepare")),
                "a group is not prepared by the caller: " + recorded);
        assertEquals("strategy-abc", group.getStrategyId());
    }

    /** A kline group is submitted, read and cancelled on the kline route, never on the ticker one. */
    @Test
    void aKlineGroupUsesTheKlineRouteEverywhere() throws Exception {
        lastResult.set(running(0, 10));
        cancelledResult.set(cancelled());

        SweepGroup group = qts.executeSweepGroup(
                        listRequest().type(DataSourceType.KLINE).build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS);
        assertTrue(group.cancel());
        group.await().get(10, TimeUnit.SECONDS);

        assertEquals("/backtest/user/kline/executeSweepGroup", call("POST", "/executeSweepGroup").path());
        assertEquals("/backtest/user/kline/executeSweepGroup/grp-1", call("GET", "/grp-1").path());
        assertEquals("/backtest/user/kline/executeSweepGroup/grp-1", call("DELETE", "/grp-1").path());
        for (Recorded r : recorded) {
            if (r.path().startsWith("/backtest/")) {
                assertTrue(r.path().startsWith("/backtest/user/kline/"), "off the kline route: " + r.path());
            }
        }
    }

    /** Acceptance answers what the group froze, the seed and the dedupe question before any run. */
    @Test
    void acceptanceCarriesTheFrozenDatasetsTheSeedAndWhetherAnythingWasCreated() throws Exception {
        acceptedBody.set(accepted(false));
        results.add(completed());

        SweepGroup group = qts.executeSweepGroup(collectionRequest().build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS);

        assertEquals("grp-1", group.getId());
        assertEquals(487221L, group.getAccepted().getSeed());
        assertEquals(44, group.getAccepted().getGridSize());
        assertEquals(88, group.getAccepted().getTotalRuns());
        assertFalse(group.getAccepted().getQueued(), "an identical group already existed");
        assertEquals(2, group.getAccepted().getDatasets().size());
        assertEquals("ds_a", group.getAccepted().getDatasets().get(0).getDatasetId());
        assertEquals("req-a", group.getAccepted().getDatasets().get(0).getRequestId());
        assertEquals("swp-b", group.getAccepted().getDatasets().get(1).getSweepId());
        group.await().get(10, TimeUnit.SECONDS);
    }

    @Test
    void rejectedSubmissionSurfacesAsExecutionError() {
        acceptedStatus.set(400);
        acceptedBody.set("{\"code\":\"BAD_REQUEST\",\"message\":\"dataset ds_a is deleted\"}");

        ExecutionException ex = assertThrows(ExecutionException.class,
                () -> qts.executeSweepGroup(listRequest().build(), fastOpts().build())
                        .get(10, TimeUnit.SECONDS));

        assertInstanceOf(QTSExecutionError.class, ex.getCause());
        assertTrue(ex.getCause().getMessage().contains("Sweep group submission failed"));
        assertTrue(ex.getCause().getMessage().contains("HTTP 400"));
        assertTrue(ex.getCause().getMessage().contains("dataset ds_a is deleted"));
    }

    // ---- request ----

    @Test
    void rejectsNamingTheDatasetsBothWays() {
        assertThrows(IllegalArgumentException.class, () -> collectionRequest()
                .datasetIds(List.of("ds_a", "ds_b")).build());
    }

    @Test
    void rejectsNamingNoDatasets() {
        assertThrows(IllegalArgumentException.class, () -> SweepGroupRequest.builder()
                .strategy("class S {}")
                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                .build());
    }

    @Test
    void rejectsExclusionsWithoutACollection() {
        assertThrows(IllegalArgumentException.class, () -> listRequest()
                .excludeDatasetIds(List.of("ds_a")).build());
    }

    @Test
    void rejectsFewerThanTwoDatasets() {
        assertThrows(IllegalArgumentException.class, () -> listRequest()
                .datasetIds(List.of("ds_a")).build());
    }

    @Test
    void rejectsAnEmptyGrid() {
        assertThrows(IllegalArgumentException.class, () -> SweepGroupRequest.builder()
                .strategy("class S {}").collectionId("dc_1").build());
    }

    @Test
    void requiresAStrategy() {
        assertThrows(NullPointerException.class, () -> SweepGroupRequest.builder()
                .collectionId("dc_1")
                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                .build());
    }

    @Test
    void aRequestIsATickerGroupWithImmutableListsUnlessItSaysOtherwise() {
        SweepGroupRequest request = collectionRequest().build();

        assertEquals(DataSourceType.TICKER, request.type());
        assertTrue(request.datasetIds().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> request.excludeDatasetIds().add("ds_y"));
        assertEquals(DataSourceType.KLINE, listRequest().type(DataSourceType.KLINE).build().type());
    }

    @Test
    void rankSendsTheTokensTheApiSpells() {
        assertEquals("winRate", SweepGroupRank.WIN_RATE.wire());
        assertEquals("profitRatio", SweepGroupRank.PROFIT_RATIO.wire());
        assertEquals("total", SweepGroupRank.TOTAL.wire());
    }

    @Test
    void optionsFillInTheDefaultPollIntervals() {
        SweepGroupOptions options = new SweepGroupOptions(null, null, null, null, null);

        assertEquals(SweepGroupOptions.DEFAULT_POLL_INTERVAL, options.pollInterval());
        assertEquals(SweepGroupOptions.DEFAULT_MAX_POLL_INTERVAL, options.maxPollInterval());
        assertNull(options.timeout());
        assertNull(options.rank());
        assertEquals(SweepGroupRank.TOTAL, SweepGroupOptions.builder().rank(SweepGroupRank.TOTAL).build().rank());
    }

    // ---- polling the leaderboard ----

    @Test
    void pollsUntilTheGroupIsNoLongerRunning() throws Exception {
        results.add(running(0, 10));
        results.add(running(1, 44));
        results.add(completed());
        List<SweepGroupProgressEvent> events = new CopyOnWriteArrayList<>();

        ExecuteSweepGroupResult result = qts.executeSweepGroup(listRequest().build(),
                        fastOpts().onProgress(events::add).build())
                .get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        assertEquals(ExecuteSweepGroupResult.StatusEnum.COMPLETED, result.getStatus());
        assertEquals(2, result.getLeaderboard().size());
        assertEquals(88L, result.getProgress().getRunsDone());

        // Percent comes from the run counts, never from the dataset counts beside them.
        List<Double> percents = events.stream()
                .filter(e -> e.stage() == BacktestStage.EXECUTING && e.percent() != null)
                .map(SweepGroupProgressEvent::percent).toList();
        assertTrue(percents.contains(50.0), "expected a run-level percent, got " + percents);
        assertTrue(events.stream().anyMatch(e -> e.snapshot() != null && e.snapshot().getDatasetsDone() != null));
    }

    /**
     * {@code PARTIAL} is terminal: every dataset's sweep has ended, one did not complete, and the
     * result names it. Treating it as running would poll a finished group forever.
     */
    @Test
    void treatsPartialAsFinishedAndNamesTheDatasetThatDidNotComplete() throws Exception {
        results.add("""
                {"groupId":"grp-1","status":"PARTIAL","rank":"winRate","datasets":[%s,%s],\
                "progress":%s,"leaderboardSize":1,"truncated":false,"leaderboard":[%s],\
                "failed":[{"datasetId":"ds_b","reason":"the strategy failed on this data"}]}"""
                .formatted(frozen("ds_a", "req-a", "swp-a", "COMPLETED"),
                        frozen("ds_b", "req-b", "swp-b", "PARTIAL"),
                        progress(2, 60), BEST_VECTOR));

        SweepGroup group = qts.executeSweepGroup(listRequest().build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS);
        ExecuteSweepGroupResult result = group.await().get(10, TimeUnit.SECONDS);

        assertEquals(ExecuteSweepGroupResult.StatusEnum.PARTIAL, result.getStatus());
        assertEquals(1, result.getFailed().size());
        assertEquals("ds_b", result.getFailed().get(0).getDatasetId());
        assertEquals("the strategy failed on this data", result.getFailed().get(0).getReason());
        assertEquals(1, result.getLeaderboard().size(), "the leaderboard counts what the datasets produced");
        assertEquals(SweepGroup.State.COMPLETED, group.getState());
    }

    /** A 200 without a body is a read that has nothing to say yet, not the end of the poll. */
    @Test
    void keepsPollingThroughAnEmptyResponse() throws Exception {
        results.add("");
        results.add(running(1, 44));
        results.add(completed());

        ExecuteSweepGroupResult result = qts.executeSweepGroup(listRequest().build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        assertNotNull(result);
        assertEquals(ExecuteSweepGroupResult.StatusEnum.COMPLETED, result.getStatus());
    }

    /**
     * {@code winRate} and {@code profitRatio} are absent, not zero, when they have no value, and each
     * {@code byDataset} cell says whether it counts as an entry.
     */
    @Test
    void absentFiguresReadAsNullAndEveryCellSaysWhetherItEntered() throws Exception {
        results.add(completed());

        ExecuteSweepGroupResult result = qts.executeSweepGroup(listRequest().build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        SweepGroupVector best = result.getLeaderboard().get(0);
        assertEquals(1.0, best.getWinRate());
        assertNull(best.getProfitRatio(), "no entry lost: the ratio is absent, not zero");
        assertTrue(best.getByDataset().stream().allMatch(SweepGroupCell::getEntered));

        SweepGroupVector idle = result.getLeaderboard().get(1);
        assertEquals(0, idle.getEntries());
        assertNull(idle.getWinRate(), "no entries: there is no rate");
        assertNull(idle.getProfitRatio());
        assertTrue(idle.getByDataset().stream().noneMatch(SweepGroupCell::getEntered));
    }

    @Test
    void sendsNoRankUnlessAsked() throws Exception {
        results.add(completed());

        qts.executeSweepGroup(listRequest().build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        assertNull(call("GET", "/executeSweepGroup/grp-1").query(),
                "no rank parameter should be sent by default");
    }

    @Test
    void sendsTheRequestedRank() throws Exception {
        results.add(completed().replace("\"rank\":\"winRate\"", "\"rank\":\"total\""));

        ExecuteSweepGroupResult result = qts.executeSweepGroup(listRequest().build(),
                        fastOpts().rank(SweepGroupRank.TOTAL).build())
                .get(10, TimeUnit.SECONDS)
                .await().get(10, TimeUnit.SECONDS);

        assertTrue(call("GET", "/executeSweepGroup/grp-1").query().contains("rank=total"));
        // The response is the authority on the order it is in.
        assertEquals("total", result.getRank());
    }

    // ---- re-reading the leaderboard ----

    /** Reading another order is a read, not a re-run: it submits and compiles nothing. */
    @Test
    void getResultRereadsInAnotherOrderWithoutSubmittingAgain() throws Exception {
        results.add(completed());

        SweepGroup group = qts.executeSweepGroup(listRequest().build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS);
        group.await().get(10, TimeUnit.SECONDS);

        long writesBefore = writeCalls();
        int callsBefore = recorded.size();

        ExecuteSweepGroupResult again = group.getResult(SweepGroupRank.PROFIT_RATIO);

        assertEquals(2, again.getLeaderboard().size());
        assertEquals(writesBefore, writeCalls(), "a re-read must not compile or submit again");
        assertEquals(callsBefore + 1, recorded.size(), "exactly one extra request");
        Recorded last = recorded.get(recorded.size() - 1);
        assertEquals("GET", last.method());
        assertEquals("/backtest/user/ticker/executeSweepGroup/grp-1", last.path());
        assertTrue(last.query().contains("rank=profitRatio"), "unexpected query: " + last.query());
    }

    /** A failing re-read is a failing read, not a failing group. */
    @Test
    void aFailingRereadSurfacesAsAPlainQtsError() throws Exception {
        results.add(completed());

        SweepGroup group = qts.executeSweepGroup(listRequest().build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS);
        group.await().get(10, TimeUnit.SECONDS);
        resultStatus.set(500);

        QTSError ex = assertThrows(QTSError.class, () -> group.getResult());
        assertFalse(ex instanceof QTSExecutionError, "a read never fails an execution");
        assertTrue(ex.getMessage().contains("Sweep group result request failed"));
        assertTrue(ex.getMessage().contains("HTTP 500"));
    }

    // ---- cancellation ----

    /**
     * The platform reports {@code CANCELLED} at once, so the poll ends there: there are no shards to
     * drain, and the datasets that had finished stay in the leaderboard.
     */
    @Test
    void cancelEndsThePollWithTheDatasetsThatHadFinished() throws Exception {
        lastResult.set(running(0, 10));
        cancelledResult.set(cancelled());

        SweepGroup group = qts.executeSweepGroup(listRequest().build(), fastOpts().build())
                .get(10, TimeUnit.SECONDS);
        assertEquals(SweepGroup.State.EXECUTING, group.getState());
        assertTrue(group.cancel());
        assertFalse(group.cancel(), "a second cancel changes nothing");

        ExecuteSweepGroupResult result = group.await().get(10, TimeUnit.SECONDS);

        assertEquals(ExecuteSweepGroupResult.StatusEnum.CANCELLED, result.getStatus());
        assertEquals(1, result.getLeaderboard().size(), "the datasets that finished stay readable");
        assertEquals(SweepGroup.State.CANCELED, group.getState());
        assertEquals("/backtest/user/ticker/executeSweepGroup/grp-1", call("DELETE", "/grp-1").path());
    }

    // ---- response fixtures ----

    private static String accepted(boolean queued) {
        return """
                {"groupId":"grp-1","queued":%s,"datasets":[%s,%s],"gridSize":44,"totalRuns":88,\
                "seed":487221}""".formatted(queued,
                frozen("ds_a", "req-a", "swp-a", null), frozen("ds_b", "req-b", "swp-b", null));
    }

    private static String frozen(String datasetId, String requestId, String sweepId, String status) {
        return "{\"datasetId\":\"" + datasetId + "\",\"versionId\":\"dsv_" + datasetId + "\","
                + "\"name\":\"" + datasetId + " 1m\",\"instrument\":\"BTC/USDT\","
                + "\"from\":\"2026-03-01T00:00:00Z\",\"to\":\"2026-03-07T00:00:00Z\","
                + "\"requestId\":\"" + requestId + "\",\"sweepId\":\"" + sweepId + "\""
                + (status == null ? "" : ",\"status\":\"" + status + "\"") + "}";
    }

    private static String progress(int datasetsDone, long runsDone) {
        return "{\"datasetsDone\":" + datasetsDone + ",\"datasets\":2,\"runsDone\":" + runsDone
                + ",\"runs\":88}";
    }

    private static String result(
            String status, String datasetStatus, String progress, int leaderboardSize, String leaderboard) {
        return """
                {"groupId":"grp-1","status":"%s","rank":"winRate","datasets":[%s,%s],"progress":%s,\
                "leaderboardSize":%d,"truncated":false,"leaderboard":[%s]}"""
                .formatted(status, frozen("ds_a", "req-a", "swp-a", datasetStatus),
                        frozen("ds_b", "req-b", "swp-b", datasetStatus), progress, leaderboardSize,
                        leaderboard);
    }

    private static String running(int datasetsDone, long runsDone) {
        return result("RUNNING", "RUNNING", progress(datasetsDone, runsDone), 0, "");
    }

    private static String completed() {
        return result("COMPLETED", "COMPLETED", progress(2, 88), 2, BEST_VECTOR + "," + IDLE_VECTOR);
    }

    private static String cancelled() {
        return result("CANCELLED", "CANCELLED", progress(1, 44), 1, BEST_VECTOR);
    }
}
