package com.qtsurfer.api.sdk.auth;

import com.qtsurfer.api.client.model.AuthTokenResponse;
import com.qtsurfer.api.client.model.AuthTokenRejected;
import com.qtsurfer.api.client.model.ExecuteSweepGroupResult;
import com.qtsurfer.api.client.model.InstrumentDetail;
import com.qtsurfer.api.client.model.ResultMap;
import com.qtsurfer.api.sdk.BacktestOutcome;
import com.qtsurfer.api.sdk.LivePaperEquityQuery;
import com.qtsurfer.api.sdk.LiveSignalsQuery;
import com.qtsurfer.api.sdk.LiveCommandRequestBuilder;
import com.qtsurfer.api.sdk.ParamAxis;
import com.qtsurfer.api.sdk.QTSurfer;
import com.qtsurfer.api.sdk.SweepGroup;
import com.qtsurfer.api.sdk.SweepGroupOptions;
import com.qtsurfer.api.sdk.SweepGroupRequest;
import com.qtsurfer.api.sdk.ValidationOutcome;
import com.qtsurfer.api.sdk.errors.QTSAuthError;
import com.qtsurfer.api.sdk.errors.QTSDownloadError;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the apikey -> JWT auth helper and for sessions whose tokens come
 * from a caller-supplied {@link TokenSource}. All HTTP traffic is served by a local
 * {@link HttpServer} on a free port — no live network calls.
 */
class AuthenticatedClientTest {

    private HttpServer server;
    private String baseUrl;
    private final List<RequestRecord> requests = new ArrayList<>();
    private final List<String> tokenResponses = new ArrayList<>();
    private final AtomicInteger tokenCalls = new AtomicInteger();
    private final List<Integer> tickerStatuses = new ArrayList<>();
    private final AtomicInteger tickerCalls = new AtomicInteger();
    private final List<Integer> validateStatuses = new ArrayList<>();
    private final AtomicInteger validateCalls = new AtomicInteger();
    private final List<Integer> resultStatuses = new ArrayList<>();
    private final AtomicInteger resultCalls = new AtomicInteger();
    private final AtomicReference<String> resultBody = new AtomicReference<>(
            "{\"state\":{\"status\":\"Completed\"},\"results\":{\"pnlTotal\":42.5}}");
    private final List<Integer> compileStatuses = new ArrayList<>();
    private final AtomicInteger compileCalls = new AtomicInteger();

    record RequestRecord(String path, String query, String method, String authorization, String apikey) {}

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.add(new RequestRecord(
                    exchange.getRequestURI().getPath(),
                    exchange.getRequestURI().getRawQuery(),
                    exchange.getRequestMethod(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("X-API-Key")));
            String path = exchange.getRequestURI().getPath();
            byte[] body;
            int status;
            String ctype;
            if (path.endsWith("/auth/token")) {
                int idx = tokenCalls.getAndIncrement();
                String resp = idx < tokenResponses.size()
                        ? tokenResponses.get(idx)
                        : tokenResponses.get(tokenResponses.size() - 1);
                if (resp.matches("^[0-9]{3}:.*")) {
                    status = Integer.parseInt(resp.substring(0, 3));
                    body = resp.substring(4).getBytes(StandardCharsets.UTF_8);
                } else {
                    status = 200;
                    body = resp.getBytes(StandardCharsets.UTF_8);
                }
                ctype = "application/json";
            } else if (path.contains("/tickers/")) {
                int idx = tickerCalls.getAndIncrement();
                status = idx < tickerStatuses.size()
                        ? tickerStatuses.get(idx)
                        : tickerStatuses.get(tickerStatuses.size() - 1);
                body = status == 200
                        ? "LASTRA-OK".getBytes(StandardCharsets.UTF_8)
                        : ("{\"error\":\"" + status + "\"}").getBytes(StandardCharsets.UTF_8);
                ctype = status == 200 ? "application/vnd.lastra" : "application/json";
            } else if (path.endsWith("/validate")) {
                int idx = validateCalls.getAndIncrement();
                status = idx < validateStatuses.size()
                        ? validateStatuses.get(idx)
                        : validateStatuses.get(validateStatuses.size() - 1);
                body = (status == 202
                        ? "{\"strategyId\":\"s1\",\"validation\":\"pending\"}"
                        : "{\"error\":\"" + status + "\"}").getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.contains("/execute/")) {
                int idx = resultCalls.getAndIncrement();
                status = idx < resultStatuses.size()
                        ? resultStatuses.get(idx)
                        : resultStatuses.get(resultStatuses.size() - 1);
                body = (status == 200
                        ? resultBody.get()
                        : "{\"error\":\"" + status + "\"}").getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/executeSweepGroup")) {
                status = 202;
                body = ("{\"groupId\":\"grp-1\",\"queued\":true,\"datasets\":[],\"gridSize\":22,"
                        + "\"totalRuns\":44,\"seed\":7}").getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.contains("/executeSweepGroup/")) {
                status = 200;
                body = ("{\"groupId\":\"grp-1\",\"status\":\"COMPLETED\",\"rank\":\"winRate\","
                        + "\"datasets\":[],\"leaderboardSize\":0,\"truncated\":false,\"leaderboard\":[]}")
                        .getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/strategy")) {
                int idx = compileCalls.getAndIncrement();
                status = idx < compileStatuses.size()
                        ? compileStatuses.get(idx)
                        : compileStatuses.get(compileStatuses.size() - 1);
                body = (status == 200
                        ? "{\"strategyId\":\"s1\"}"
                        : "{\"error\":\"" + status + "\"}").getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/instruments")) {
                status = 200;
                body = (path.contains("robinhood")
                        ? "{\"data\":[],\"meta\":{\"venueType\":\"dex\"},\"_links\":{}}"
                        : "{\"data\":[{\"id\":\"BTC/USDT\",\"symbol\":\"BTC/USDT\",\"base\":\"BTC\",\"quote\":\"USDT\"}],"
                            + "\"meta\":{\"venueType\":\"cex\"},\"_links\":{}}")
                        .getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/account/usage")) {
                status = 200;
                body = ("{\"datasetsUsed\":1,\"datasetBytesUsed\":12,\"signalsUsed\":2,"
                        + "\"signalBytesUsed\":34,\"strategiesUsed\":1,\"strategyBytesUsed\":56,"
                        + "\"storageBytesUsed\":102,\"_links\":{}}").getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/account")) {
                status = 200;
                body = ("{\"userId\":\"user-1\",\"tier\":\"free\",\"maxDatasets\":10,"
                        + "\"maxDatasetBytes\":1000,\"maxTotalStorageBytes\":5000,\"scopes\":{\"exchanges\":[\"read\"]},"
                        + "\"_links\":{\"usage\":{\"href\":\"/v1/account/usage\"}}}")
                        .getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/strategies")) {
                status = 200;
                body = "{\"strategies\":[]}".getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/datasets")) {
                status = 200;
                body = "{\"datasets\":[]}".getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/commands")) {
                status = 202;
                body = "{\"runId\":\"run-1\",\"commandId\":\"cmd-1\",\"effectiveAtMs\":1758330015000}"
                        .getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/paper/equity")) {
                status = 200;
                body = ("{\"meta\":{\"inputPointCount\":0,\"outputPointCount\":0,"
                        + "\"resampled\":false,\"differential\":false,\"outMode\":\"ARRAY\"},"
                        + "\"points\":[],\"currency\":\"USDT\",\"measure\":\"equity\",\"gaps\":[],"
                        + "\"_links\":{\"next\":{\"href\":"
                        + "\"/v1/live/run-1/paper/equity?cursor=next-equity&currency=USDT&instrument=BTC%2FUSDT&measure=totalPnl&sinceMs=100&outMode=SHORT&differential=true&limit=3\"}}}")
                        .getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/paper")) {
                status = 200;
                body = "{\"runId\":\"run-1\",\"stage\":\"LIVE\",\"accounts\":[]}"
                        .getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/signals")) {
                status = 200;
                body = ("{\"signals\":[],\"_links\":{\"next\":{\"href\":"
                        + "\"/v1/live/run-1/signals?cursor=next-signals&limit=4&instrument=ETH%2FUSDT"
                        + "&type=paper&sinceMs=123\"}}}").getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else if (path.endsWith("/live")) {
                status = 200;
                body = "{\"runs\":[],\"_links\":{}}".getBytes(StandardCharsets.UTF_8);
                ctype = "application/json";
            } else {
                status = 404;
                body = new byte[0];
                ctype = "application/json";
            }
            exchange.getResponseHeaders().add("Content-Type", ctype);
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            try (var os = exchange.getResponseBody()) {
                if (body.length > 0) os.write(body);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static String jwt(String access, String tier) {
        return jwt(access, tier, 3600);
    }

    private static String jwt(String access, String tier, int expiresIn) {
        return "{\"access_token\":\"" + access
                + "\",\"token_type\":\"Bearer\",\"expires_in\":" + expiresIn + ",\"tier\":\""
                + tier + "\",\"scopes\":{\"exchanges\":[\"read\"],\"backtests\":[\"read\",\"execute\"]}}";
    }

    private AuthOptions opts() {
        return AuthOptions.builder().baseUrl(baseUrl).build();
    }

    @Test
    void usesExplicitApikeyForTheMintCall() {
        tokenResponses.add(jwt("jwt-explicit", "free"));
        AuthenticatedClient session = QTSurfer.authenticate("ak_explicit", opts());
        assertEquals("jwt-explicit", session.token().getAccessToken());
        assertEquals(List.of("read", "execute"), session.token().getScopes().get("backtests"));
        assertEquals(1, tokenCalls.get());
        RequestRecord first = requests.get(0);
        assertEquals("ak_explicit", first.apikey());
        assertEquals("POST", first.method());
    }

    @Test
    void authenticatedClientReadsAccountAndLiveOperations() {
        tokenResponses.add(jwt("jwt-live", "free"));
        AuthenticatedClient session = QTSurfer.authenticate("ak_live", opts());

        assertEquals("free", session.getAccount().getTier());
        assertEquals(List.of("read"), session.getAccount().getScopes().get("exchanges"));
        assertTrue(session.getPools("robinhood", "uniswap-v3").isEmpty());
        assertEquals(102L, session.getAccountUsage().getStorageBytesUsed());
        assertEquals(0, session.listLive(null, 20).getRuns().size());
        assertTrue(session.getStrategies(true).isEmpty());
        assertTrue(session.getDatasets(true).isEmpty());
        assertTrue(requests.stream().anyMatch(r -> r.path().equals("/v1/strategies")
                && r.query().contains("includeDeleted=true")));
        assertTrue(requests.stream().anyMatch(r -> r.path().equals("/v1/datasets")
                && r.query().contains("includeDeleted=true")));
        assertTrue(requests.stream().filter(r -> r.path().startsWith("/v1/account")
                || r.path().equals("/v1/live")).allMatch(r -> "Bearer jwt-live".equals(r.authorization())));
    }

    @Test
    void authenticatedClientRunsASweepGroupWithItsOwnToken() throws Exception {
        tokenResponses.add(jwt("jwt-group", "pro"));
        compileStatuses.add(200);
        AuthenticatedClient session = QTSurfer.authenticate("ak_group", opts());

        SweepGroup group = session.executeSweepGroup(
                        SweepGroupRequest.builder()
                                .strategy("class S {}")
                                .datasetIds(List.of("ds_a", "ds_b"))
                                .param("rsiPeriod", ParamAxis.range(7, 28, 1))
                                .build(),
                        SweepGroupOptions.builder()
                                .pollInterval(Duration.ofMillis(5))
                                .maxPollInterval(Duration.ofMillis(10))
                                .build())
                .get(10, TimeUnit.SECONDS);

        assertEquals("grp-1", group.getId());
        assertEquals(7L, group.getAccepted().getSeed());
        assertEquals(ExecuteSweepGroupResult.StatusEnum.COMPLETED,
                group.await().get(10, TimeUnit.SECONDS).getStatus());
        assertTrue(requests.stream().anyMatch(r -> r.path().equals("/v1/backtest/user/ticker/executeSweepGroup")
                && "POST".equals(r.method())));
        assertTrue(requests.stream().filter(r -> r.path().contains("/executeSweepGroup"))
                .allMatch(r -> "Bearer jwt-group".equals(r.authorization())));
    }

    @Test
    void authenticatedClientReadsPaperAndPreservesLivePageFilters() {
        tokenResponses.add(jwt("jwt-paper", "pro"));
        AuthenticatedClient session = QTSurfer.authenticate("ak_paper", opts());

        assertEquals("cmd-1", session.sendLiveCommand("run-1", LiveCommandRequestBuilder.builder()
                .command("rebalance")
                .property("targetWeight", 0.25)).getCommandId());

        assertEquals("run-1", session.getLiveRunPaper("run-1").getRunId());
        var equity = session.getLiveRunPaperEquity("run-1", LivePaperEquityQuery.builder()
                .currency("USDT")
                .instrument("BTC/USDT")
                .measure(com.qtsurfer.api.client.model.LivePaperEquityCurve.MeasureEnum.TOTAL_PNL)
                .sinceMs(100L)
                .outMode(com.qtsurfer.api.client.model.EquityCurveOutMode.SHORT)
                .differential(true)
                .limit(3)
                .build());
        assertTrue(session.getNextLiveRunPaperEquity("run-1", equity).isPresent());

        var signals = session.getLiveSignals("run-1", LiveSignalsQuery.builder()
                .sinceMs(123L)
                .instrument("ETH/USDT")
                .type("paper")
                .limit(4)
                .build());
        assertTrue(session.getNextLiveSignals("run-1", signals).isPresent());

        assertTrue(requests.stream().anyMatch(request -> request.path().endsWith("/paper/equity")
                && request.query().contains("currency=USDT") && request.query().contains("limit=3")
                && request.query().contains("instrument=BTC%2FUSDT")
                && request.query().contains("measure=totalPnl")
                && request.query().contains("differential=true")));
        assertTrue(requests.stream().anyMatch(request -> request.path().endsWith("/signals")
                && request.query().contains("type=paper") && request.query().contains("instrument=ETH%2FUSDT")));
        assertTrue(requests.stream().filter(request -> request.path().endsWith("/paper")
                || request.path().endsWith("/paper/equity") || request.path().endsWith("/signals"))
                .allMatch(request -> "Bearer jwt-paper".equals(request.authorization())));
        assertTrue(requests.stream().filter(request -> request.path().endsWith("/commands"))
                .allMatch(request -> "Bearer jwt-paper".equals(request.authorization())));
    }

    @Test
    void readsApikeyFromEnvWhenNoArgPassed() {
        // End-to-end: a null arg with no env raises QTSAuthError.
        AuthOptions o = opts();
        QTSAuthError ex = assertThrows(QTSAuthError.class, () -> QTSurfer.authenticate(null, o));
        assertTrue(ex.getMessage().contains("QTSURFER_APIKEY"));
    }

    @Test
    void resolveApikeyPrefersExplicitOverEnv() {
        // env-var resolution is unit-tested via the package-private overload
        // (the process env can't be mutated portably in a JUnit test).
        assertEquals("ak_arg",
                AuthenticatedClient.resolveApikey("ak_arg", "ak_env"));
        assertEquals("ak_env",
                AuthenticatedClient.resolveApikey(null, "ak_env"));
        assertEquals("ak_env",
                AuthenticatedClient.resolveApikey("", "ak_env"));
        assertEquals("ak_env",
                AuthenticatedClient.resolveApikey("   ", "ak_env"));
        assertThrows(QTSAuthError.class,
                () -> AuthenticatedClient.resolveApikey(null, null));
        assertThrows(QTSAuthError.class,
                () -> AuthenticatedClient.resolveApikey(null, ""));
    }

    @Test
    void blankApikeyTreatedAsMissing() {
        QTSAuthError ex = assertThrows(QTSAuthError.class, () -> QTSurfer.authenticate("   ", opts()));
        assertTrue(ex.getMessage().contains("apikey"));
    }

    @Test
    void mintFailureSurfacesAsQtsAuthError() {
        tokenResponses.add("401:{\"error\":\"invalid_credentials\"}");
        QTSAuthError ex = assertThrows(QTSAuthError.class,
                () -> QTSurfer.authenticate("ak_bad", opts()));
        assertTrue(ex.getMessage().contains("401"));
        assertEquals(AuthTokenRejected.ErrorEnum.INVALID_CREDENTIALS,
                ex.getAuthTokenRejected().orElseThrow().getError());
        assertTrue(ex.getAuthTokenError().isEmpty());
    }

    @Test
    void scopeFreeKeyFailurePreservesTypedCodeAndDoesNotRetry() {
        tokenResponses.add("403:{\"code\":\"apikey_without_scopes\","
                + "\"message\":\"Create a key with at least one scope in the web app.\"}");

        QTSAuthError ex = assertThrows(QTSAuthError.class,
                () -> QTSurfer.authenticate("ak_no_scopes", opts()));

        assertEquals(403, ex.getStatusCode().orElseThrow());
        assertEquals("apikey_without_scopes", ex.getAuthTokenError().orElseThrow().getCode().getValue());
        assertTrue(ex.getAuthTokenError().orElseThrow().getMessage().contains("at least one scope"));
        assertEquals(1, tokenCalls.get());
    }

    @Test
    void saveCalledOnTokenStoreOnEachMint() {
        tokenResponses.add(jwt("jwt-stored", "elite"));
        AtomicReference<AuthTokenResponse> stored = new AtomicReference<>();
        AtomicInteger saves = new AtomicInteger();
        TokenStore store = new TokenStore() {
            @Override public AuthTokenResponse load() { return null; }
            @Override public void save(AuthTokenResponse t) { stored.set(t); saves.incrementAndGet(); }
            @Override public void clear() { stored.set(null); }
        };
        QTSurfer.authenticate("ak", AuthOptions.builder().baseUrl(baseUrl).store(store).build());
        assertEquals(1, saves.get());
        assertNotNull(stored.get());
        assertEquals("jwt-stored", stored.get().getAccessToken());
        assertEquals(List.of("read", "execute"), stored.get().getScopes().get("backtests"));
    }

    @Test
    void seedsFromTokenStoreWithoutMintingWhenLoadReturnsToken() {
        AuthTokenResponse cached = new AuthTokenResponse();
        cached.setAccessToken("jwt-cached");
        cached.setTokenType(AuthTokenResponse.TokenTypeEnum.BEARER);
        cached.setExpiresIn(3600);
        TokenStore store = new TokenStore() {
            @Override public AuthTokenResponse load() { return cached; }
            @Override public void save(AuthTokenResponse t) {}
            @Override public void clear() {}
        };
        // No tokenResponses primed; if the SDK mints, the server returns 404.
        AuthenticatedClient session = QTSurfer.authenticate("ak",
                AuthOptions.builder().baseUrl(baseUrl).store(store).build());
        assertEquals("jwt-cached", session.token().getAccessToken());
        assertEquals(0, tokenCalls.get());
    }

    @Test
    void refreshOn401RetriesAndSucceeds() throws IOException {
        tokenResponses.add(jwt("jwt-1", "free"));
        tokenResponses.add(jwt("jwt-2", "free"));
        tickerStatuses.add(401);
        tickerStatuses.add(200);

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        try (InputStream in = session.tickers("binance", "BTC", "USDT", "2026-01-15T10")) {
            byte[] all = in.readAllBytes();
            assertEquals("LASTRA-OK", new String(all, StandardCharsets.UTF_8));
        }
        // 2 mints: initial + refresh.
        assertEquals(2, tokenCalls.get());
        // 2 ticker calls: original (401) + retry (200).
        assertEquals(2, tickerCalls.get());
        // Second ticker carried the refreshed JWT.
        RequestRecord retried = requests.stream()
                .filter(r -> r.path().contains("/tickers/"))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertEquals("Bearer jwt-2", retried.authorization());
    }

    @Test
    void refreshOn401FailsWhenRetryAlso401() {
        tokenResponses.add(jwt("jwt-1", "free"));
        tokenResponses.add(jwt("jwt-2", "free"));
        tickerStatuses.add(401);
        tickerStatuses.add(401);

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        assertThrows(QTSDownloadError.class,
                () -> session.tickers("binance", "BTC", "USDT", "2026-01-15T10"));
        assertEquals(2, tokenCalls.get());
        assertEquals(2, tickerCalls.get());
    }

    @Test
    void proactiveRefreshBeforeExpiryMintsAgainWithoutA401() throws IOException {
        // expires_in (5s) is well inside the fixed REFRESH_SKEW (30s), so the very first
        // token is already treated as due for renewal by the time the next call checks it.
        tokenResponses.add(jwt("jwt-1", "free", 5));
        tokenResponses.add(jwt("jwt-2", "free"));

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        assertEquals("jwt-1", session.token().getAccessToken());

        List<InstrumentDetail> instruments = session.instruments("binance");
        assertEquals(1, instruments.size());

        // Refreshed proactively (no 401 anywhere): initial mint + one more before the call.
        assertEquals(2, tokenCalls.get());
        assertEquals("jwt-2", session.token().getAccessToken());
        RequestRecord instrumentsCall = requests.stream()
                .filter(r -> r.path().endsWith("/instruments"))
                .findFirst()
                .orElseThrow();
        assertEquals("Bearer jwt-2", instrumentsCall.authorization());
    }

    @Test
    void freshTokenIsNotProactivelyRefreshed() {
        tokenResponses.add(jwt("jwt-1", "free")); // expires_in: 3600, well outside REFRESH_SKEW

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        session.instruments("binance");

        // No proactive refresh — the one mint from authenticate() is still good.
        assertEquals(1, tokenCalls.get());
        assertEquals("jwt-1", session.token().getAccessToken());
    }

    @Test
    void compileParticipatesInRefreshOn401() {
        // Reproduces the reported bug: compile talks to its endpoint directly rather than
        // through the generated client, and used to throw with no recognizable cause on a
        // 401, so this retry never fired for it specifically.
        tokenResponses.add(jwt("jwt-1", "free"));
        tokenResponses.add(jwt("jwt-2", "free"));
        compileStatuses.add(401);
        compileStatuses.add(200);

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        var strategy = session.compile("public class S {}").join();
        assertEquals("s1", strategy.id());

        assertEquals(2, tokenCalls.get());
        assertEquals(2, compileCalls.get());
        RequestRecord retried = requests.stream()
                .filter(r -> r.path().endsWith("/strategy"))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertEquals("Bearer jwt-2", retried.authorization());
    }

    @Test
    void non401ErrorsAreNotRetried() {
        tokenResponses.add(jwt("jwt-1", "free"));
        tickerStatuses.add(404);

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        assertThrows(QTSDownloadError.class,
                () -> session.tickers("binance", "BTC", "USDT", "2026-01-15T10"));
        // Only the initial mint — no refresh.
        assertEquals(1, tokenCalls.get());
        assertEquals(1, tickerCalls.get());
    }

    @Test
    void validateStrategyParticipatesInRefreshOn401() {
        tokenResponses.add(jwt("jwt-1", "free"));
        tokenResponses.add(jwt("jwt-2", "free"));
        validateStatuses.add(401);
        validateStatuses.add(202);

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        ValidationOutcome outcome = session.validateStrategy("s1");

        // The retried call answered 202: it queued a check.
        assertTrue(outcome.queued());
        assertInstanceOf(ValidationOutcome.Queued.class, outcome);
        assertEquals("s1", outcome.strategyId());
        assertEquals(2, tokenCalls.get());
        assertEquals(2, validateCalls.get());
        RequestRecord retried = requests.stream()
                .filter(r -> r.path().endsWith("/validate"))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertEquals("POST", retried.method());
        assertEquals("/v1/strategy/s1/validate", retried.path());
        assertEquals("Bearer jwt-2", retried.authorization());
    }

    @Test
    void backtestResultParticipatesInRefreshOn401() {
        tokenResponses.add(jwt("jwt-1", "free"));
        tokenResponses.add(jwt("jwt-2", "free"));
        resultStatuses.add(401);
        resultStatuses.add(200);

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        BacktestOutcome outcome = session.backtestResult("binance", "exec-1");

        ResultMap result = assertInstanceOf(BacktestOutcome.Completed.class, outcome).results();
        assertEquals(42.5, result.getPnlTotal());
        assertEquals(2, tokenCalls.get());
        assertEquals(2, resultCalls.get());
        RequestRecord retried = requests.stream()
                .filter(r -> r.path().contains("/execute/"))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertEquals("GET", retried.method());
        assertEquals("/v1/backtest/binance/ticker/execute/exec-1", retried.path());
        assertEquals("Bearer jwt-2", retried.authorization());
    }

    @Test
    void backtestResultOfAKlineRunReadsTheKlineRoute() {
        tokenResponses.add(jwt("jwt-1", "free"));
        resultStatuses.add(200);

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        BacktestOutcome outcome = session.getBacktestResult(
                "user", com.qtsurfer.api.client.model.DataSourceType.KLINE, "exec-k");

        assertInstanceOf(BacktestOutcome.Completed.class, outcome);
        RequestRecord read = requests.stream().filter(r -> r.path().contains("/execute/")).findFirst().orElseThrow();
        assertEquals("/v1/backtest/user/kline/execute/exec-k", read.path());
    }

    /** The session the MCP server uses must read a result whose echoed params hold a number or a boolean. */
    @Test
    void backtestResultReadsNumericAndBooleanParamsEchoedBack() {
        tokenResponses.add(jwt("jwt-1", "free"));
        resultStatuses.add(200);
        resultBody.set("""
                {"state":{"status":"Completed"},"results":{"totalTrades":72,\
                "params":{"cycle.seconds":20,"enabled":true,"label":"x"}}}""");

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        BacktestOutcome outcome = session.backtestResult("binance", "exec-1");

        ResultMap result = assertInstanceOf(BacktestOutcome.Completed.class, outcome).results();
        assertEquals(72L, result.getTotalTrades());
        assertEquals(3, result.getParams().size());
        assertEquals(Boolean.TRUE, result.getParams().get("enabled").getActualInstance());
        assertEquals("x", result.getParams().get("label").getActualInstance());
    }

    @Test
    void segmentInstrumentsHitsTheSegmentPathAndUnwrapsTheEnvelope() {
        tokenResponses.add(jwt("jwt-1", "free"));

        AuthenticatedClient session = QTSurfer.authenticate("ak", opts());
        List<InstrumentDetail> instruments = session.instruments("binance", "futures");

        assertEquals(1, instruments.size());
        assertEquals("BTC/USDT", instruments.get(0).getId());
        RequestRecord recorded = requests.stream()
                .filter(r -> r.path().endsWith("/instruments"))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertEquals("/v1/exchange/binance/futures/instruments", recorded.path());
    }

    @Test
    void clearWipesTheCachedTokenAndStore() {
        tokenResponses.add(jwt("jwt-c", "free"));
        AtomicReference<AuthTokenResponse> stored = new AtomicReference<>();
        TokenStore store = new TokenStore() {
            @Override public AuthTokenResponse load() { return null; }
            @Override public void save(AuthTokenResponse t) { stored.set(t); }
            @Override public void clear() { stored.set(null); }
        };
        AuthenticatedClient session = QTSurfer.authenticate("ak",
                AuthOptions.builder().baseUrl(baseUrl).store(store).build());
        assertNotNull(session.token());
        assertNotNull(stored.get());

        session.clear();
        assertNull(session.token());
        assertNull(stored.get());
    }

    // ---- Token-source sessions ----

    /** Hands out the given tokens in order (the last one repeats) and counts calls. */
    private static final class QueueSource implements TokenSource {
        private final List<AuthTokenResponse> tokens;
        final AtomicInteger calls = new AtomicInteger();

        QueueSource(AuthTokenResponse... tokens) {
            this.tokens = List.of(tokens);
        }

        @Override
        public AuthTokenResponse fetch() {
            int idx = calls.getAndIncrement();
            return tokens.get(Math.min(idx, tokens.size() - 1));
        }
    }

    private static AuthTokenResponse sourceToken(String access, Integer expiresIn) {
        AuthTokenResponse t = new AuthTokenResponse();
        t.setAccessToken(access);
        t.setTokenType(AuthTokenResponse.TokenTypeEnum.BEARER);
        t.setExpiresIn(expiresIn);
        return t;
    }

    /** A token-source session never touches the token endpoint and never sends an API key. */
    private void assertNoApiKeyExchange() {
        assertEquals(0, tokenCalls.get());
        assertTrue(requests.stream().noneMatch(r -> r.path().endsWith("/auth/token")));
        assertTrue(requests.stream().allMatch(r -> r.apikey() == null));
    }

    @Test
    void tokenSourceTokenIsUsedAsBearerAndNoApiKeyIsSent() {
        QueueSource source = new QueueSource(sourceToken("jwt-src", 3600));

        AuthenticatedClient session = QTSurfer.withTokenSource(source, opts());

        // The initial fetch happens at construction and sends nothing.
        assertEquals("jwt-src", session.token().getAccessToken());
        assertEquals(1, source.calls.get());
        assertTrue(requests.isEmpty());

        session.instruments("binance");

        RequestRecord call = requests.stream()
                .filter(r -> r.path().endsWith("/instruments"))
                .findFirst()
                .orElseThrow();
        assertEquals("Bearer jwt-src", call.authorization());
        assertNoApiKeyExchange();
        // A fresh token is not fetched again.
        assertEquals(1, source.calls.get());
    }

    @Test
    void tokenSourceTokenWithoutExpiresInIsAssumedToLastAnHour() {
        QueueSource source = new QueueSource(sourceToken("jwt-src", null));

        AuthenticatedClient session = AuthenticatedClient.withTokenSource(source, opts());
        session.instruments("binance");
        session.instruments("binance");

        assertEquals(1, source.calls.get());
        assertNoApiKeyExchange();
    }

    @Test
    void tokenSourceProactiveRefreshNearExpiryCallsTheSourceAgain() {
        // expires_in (5s) is inside the refresh skew, so the first token is already due.
        QueueSource source = new QueueSource(sourceToken("jwt-1", 5), sourceToken("jwt-2", 3600));

        AuthenticatedClient session = QTSurfer.withTokenSource(source, opts());
        assertEquals("jwt-1", session.token().getAccessToken());

        assertEquals(1, session.instruments("binance").size());

        assertEquals(2, source.calls.get());
        assertEquals("jwt-2", session.token().getAccessToken());
        RequestRecord call = requests.stream()
                .filter(r -> r.path().endsWith("/instruments"))
                .findFirst()
                .orElseThrow();
        assertEquals("Bearer jwt-2", call.authorization());
        assertNoApiKeyExchange();
    }

    @Test
    void tokenSource401CallsTheSourceOnceAndRetriesOnce() throws IOException {
        QueueSource source = new QueueSource(sourceToken("jwt-1", 3600), sourceToken("jwt-2", 3600));
        tickerStatuses.add(401);
        tickerStatuses.add(200);

        AuthenticatedClient session = QTSurfer.withTokenSource(source, opts());
        try (InputStream in = session.tickers("binance", "BTC", "USDT", "2026-01-15T10")) {
            assertEquals("LASTRA-OK", new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }

        // Initial fetch + exactly one more for the 401; original call + exactly one retry.
        assertEquals(2, source.calls.get());
        assertEquals(2, tickerCalls.get());
        List<RequestRecord> tickerRequests = requests.stream()
                .filter(r -> r.path().contains("/tickers/"))
                .toList();
        assertEquals("Bearer jwt-1", tickerRequests.get(0).authorization());
        assertEquals("Bearer jwt-2", tickerRequests.get(1).authorization());
        assertEquals("jwt-2", session.token().getAccessToken());
        assertNoApiKeyExchange();
    }

    @Test
    void tokenSourceSecond401IsSurfacedAfterASingleRetry() {
        QueueSource source = new QueueSource(sourceToken("jwt-1", 3600), sourceToken("jwt-2", 3600));
        tickerStatuses.add(401);
        tickerStatuses.add(401);

        AuthenticatedClient session = QTSurfer.withTokenSource(source, opts());
        assertThrows(QTSDownloadError.class,
                () -> session.tickers("binance", "BTC", "USDT", "2026-01-15T10"));

        assertEquals(2, source.calls.get());
        assertEquals(2, tickerCalls.get());
        assertNoApiKeyExchange();
    }

    @Test
    void tokenSourceCompileParticipatesInRefreshOn401() {
        QueueSource source = new QueueSource(sourceToken("jwt-1", 3600), sourceToken("jwt-2", 3600));
        compileStatuses.add(401);
        compileStatuses.add(200);

        AuthenticatedClient session = QTSurfer.withTokenSource(source, opts());
        assertEquals("s1", session.compile("public class S {}").join().id());

        assertEquals(2, source.calls.get());
        assertEquals(2, compileCalls.get());
        RequestRecord retried = requests.stream()
                .filter(r -> r.path().endsWith("/strategy"))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertEquals("Bearer jwt-2", retried.authorization());
        assertNoApiKeyExchange();
    }

    @Test
    void tokenSourceFailingAtCreationSurfacesAsQtsAuthError() {
        IOException boom = new IOException("boom");
        TokenSource failing = () -> { throw boom; };

        QTSAuthError ex = assertThrows(QTSAuthError.class, () -> QTSurfer.withTokenSource(failing, opts()));

        assertSame(boom, ex.getCause());
        assertTrue(ex.getMessage().contains("token source"));
        assertTrue(requests.isEmpty());
    }

    @Test
    void tokenSourceFailingOnRefreshSurfacesAsQtsAuthErrorAndDoesNotRetry() {
        IllegalStateException boom = new IllegalStateException("no token for you");
        AtomicInteger calls = new AtomicInteger();
        TokenSource source = () -> {
            if (calls.getAndIncrement() == 0) return sourceToken("jwt-1", 3600);
            throw boom;
        };
        tickerStatuses.add(401);
        tickerStatuses.add(200);

        AuthenticatedClient session = QTSurfer.withTokenSource(source, opts());
        QTSAuthError ex = assertThrows(QTSAuthError.class,
                () -> session.tickers("binance", "BTC", "USDT", "2026-01-15T10"));

        assertSame(boom, ex.getCause());
        assertEquals(2, calls.get());
        // The original call was the only one: there was no token to retry with.
        assertEquals(1, tickerCalls.get());
        assertNoApiKeyExchange();
    }

    @Test
    void tokenSourceQtsAuthErrorPassesThroughUnchanged() {
        QTSAuthError own = new QTSAuthError("upstream said no");
        TokenSource failing = () -> { throw own; };

        QTSAuthError ex = assertThrows(QTSAuthError.class, () -> QTSurfer.withTokenSource(failing, opts()));

        assertSame(own, ex);
    }

    @Test
    void tokenSourceInterruptedKeepsTheInterruptFlag() {
        TokenSource interrupted = () -> { throw new InterruptedException("stop"); };
        try {
            QTSAuthError ex = assertThrows(QTSAuthError.class,
                    () -> QTSurfer.withTokenSource(interrupted, opts()));
            assertInstanceOf(InterruptedException.class, ex.getCause());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void tokenSourceWithoutAUsableTokenIsRejected() {
        assertThrows(QTSAuthError.class, () -> QTSurfer.withTokenSource(() -> null, opts()));
        assertThrows(QTSAuthError.class,
                () -> QTSurfer.withTokenSource(() -> sourceToken(null, 3600), opts()));
        assertThrows(QTSAuthError.class,
                () -> QTSurfer.withTokenSource(() -> sourceToken("  ", 3600), opts()));
        assertTrue(requests.isEmpty());
    }

    @Test
    void tokenSourceTokensAreMirroredToTheStoreOnEveryFetch() {
        QueueSource source = new QueueSource(sourceToken("jwt-1", 3600), sourceToken("jwt-2", 3600));
        AtomicReference<AuthTokenResponse> stored = new AtomicReference<>();
        AtomicInteger saves = new AtomicInteger();
        TokenStore store = new TokenStore() {
            @Override public AuthTokenResponse load() { return null; }
            @Override public void save(AuthTokenResponse t) { stored.set(t); saves.incrementAndGet(); }
            @Override public void clear() { stored.set(null); }
        };

        AuthenticatedClient session = QTSurfer.withTokenSource(source,
                AuthOptions.builder().baseUrl(baseUrl).store(store).build());
        assertEquals(1, saves.get());
        assertEquals("jwt-1", stored.get().getAccessToken());

        session.refresh();
        assertEquals(2, saves.get());
        assertEquals("jwt-2", stored.get().getAccessToken());

        session.clear();
        assertNull(session.token());
        assertNull(stored.get());
    }

    @Test
    void tokenSourceIsNotCalledWhileTheStoreStillHoldsAToken() {
        AuthTokenResponse persisted = sourceToken("jwt-persisted", 3600);
        TokenStore store = new TokenStore() {
            @Override public AuthTokenResponse load() { return persisted; }
            @Override public void save(AuthTokenResponse t) {}
            @Override public void clear() {}
        };
        QueueSource source = new QueueSource(sourceToken("jwt-from-source", 3600));

        AuthenticatedClient session = QTSurfer.withTokenSource(source,
                AuthOptions.builder().baseUrl(baseUrl).store(store).build());

        assertEquals("jwt-persisted", session.token().getAccessToken());
        assertEquals(0, source.calls.get());
        assertNoApiKeyExchange();
    }

    @Test
    void withTokenSourceRequiresASourceAndDefaultsTheOptions() {
        assertThrows(NullPointerException.class, () -> QTSurfer.withTokenSource(null, opts()));

        // Creating the session sends nothing, so default options need no network here.
        AuthenticatedClient viaNullOptions =
                AuthenticatedClient.withTokenSource(() -> sourceToken("jwt-src", 3600), null);
        assertEquals(AuthOptions.DEFAULT_BASE_URL, viaNullOptions.options().baseUrl());
        AuthenticatedClient viaOverload = QTSurfer.withTokenSource(() -> sourceToken("jwt-src", 3600));
        assertEquals(AuthOptions.DEFAULT_BASE_URL, viaOverload.options().baseUrl());
        assertFalse(viaOverload.token().getAccessToken().isBlank());
    }
}
