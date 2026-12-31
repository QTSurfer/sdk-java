package com.qtsurfer.api.sdk.auth;

import com.qtsurfer.api.client.model.BacktestList;
import com.qtsurfer.api.client.model.SweepGroupValidation;
import com.qtsurfer.api.sdk.BacktestHistoryQuery;
import com.qtsurfer.api.client.model.ExchangeListingPage;
import com.qtsurfer.api.client.model.GetLiveRunPaperEquity200Response;
import com.qtsurfer.api.client.model.LiveAttachmentSignals;
import com.qtsurfer.api.client.model.LivePaperAccountList;
import com.qtsurfer.api.client.model.LivePaperCurvesAcrossRuns;
import com.qtsurfer.api.client.model.LivePaperEquityCurves;
import com.qtsurfer.api.client.model.LivePaperInstrumentList;
import com.qtsurfer.api.client.model.LivePaperPnl;
import com.qtsurfer.api.client.model.LivePaperRunsSummary;
import com.qtsurfer.api.client.model.LivePaperSummary;
import com.qtsurfer.api.sdk.PlanSnapshot;
import com.qtsurfer.api.sdk.internal.Plans;
import com.qtsurfer.api.sdk.internal.PaperReads;
import com.qtsurfer.api.sdk.MarketListingsQuery;
import com.qtsurfer.api.sdk.PaperCurvesQuery;
import com.qtsurfer.api.sdk.PaperInstrumentsQuery;
import com.qtsurfer.api.sdk.PaperRunsQuery;
import com.qtsurfer.api.sdk.PaperSnapshot;
import com.qtsurfer.api.client.api.AccountApi;
import com.qtsurfer.api.client.api.AuthApi;
import com.qtsurfer.api.client.api.BacktestingApi;
import com.qtsurfer.api.client.api.DatasetApi;
import com.qtsurfer.api.client.api.ExchangeApi;
import com.qtsurfer.api.client.api.LiveExecutionApi;
import com.qtsurfer.api.client.api.StrategyApi;
import com.qtsurfer.api.client.binary.ExchangeBinaryDownloads;
import com.qtsurfer.api.client.binary.BinaryDownload;
import com.qtsurfer.api.client.model.PoolDetail;
import com.qtsurfer.api.sdk.internal.MarketCatalogues;
import com.qtsurfer.api.client.invoker.ApiClient;
import com.qtsurfer.api.client.invoker.QTSurferFailoverHttpClient;
import com.qtsurfer.api.client.invoker.ApiException;
import com.qtsurfer.api.client.model.Account;
import com.qtsurfer.api.client.model.PlanList;
import com.qtsurfer.api.client.model.SweepValidation;
import com.qtsurfer.api.client.model.AccountUsage;
import com.qtsurfer.api.client.model.AuthTokenResponse;
import com.qtsurfer.api.client.model.Collection;
import com.qtsurfer.api.client.model.CollectionCreateRequest;
import com.qtsurfer.api.client.model.CollectionDeleted;
import com.qtsurfer.api.client.model.CollectionUpdateRequest;
import com.qtsurfer.api.client.model.CreateDatasetRequest;
import com.qtsurfer.api.client.model.DatasetMoveRequest;
import com.qtsurfer.api.client.model.Dataset;
import com.qtsurfer.api.client.model.DataSourceType;
import com.qtsurfer.api.client.model.DatasetCreated;
import com.qtsurfer.api.client.model.DatasetImportCreated;
import com.qtsurfer.api.client.model.DatasetImportRequest;
import com.qtsurfer.api.client.model.DatasetImportState;
import com.qtsurfer.api.client.model.DatasetUploadState;
import com.qtsurfer.api.client.model.DatasetUploadSession;
import com.qtsurfer.api.client.model.DatasetWithLinks;
import com.qtsurfer.api.client.model.EquityCurveOutMode;
import com.qtsurfer.api.client.model.EquityCurveResult;
import com.qtsurfer.api.client.model.Exchange;
import com.qtsurfer.api.client.model.FinalizeDatasetUpload202Response;
import com.qtsurfer.api.client.model.InstrumentDetail;
import com.qtsurfer.api.client.model.AttachLiveSourceRequest;
import com.qtsurfer.api.client.model.LiveAttachmentAccepted;
import com.qtsurfer.api.client.model.LiveParamsUpdateResult;
import com.qtsurfer.api.client.model.LiveConnectionToken;
import com.qtsurfer.api.client.model.LiveCommandResult;
import com.qtsurfer.api.client.model.LiveListResponse;
import com.qtsurfer.api.client.model.LivePaper;
import com.qtsurfer.api.client.model.LivePaperEquityCurve;
import com.qtsurfer.api.client.model.LiveRun;
import com.qtsurfer.api.client.model.LiveRunCompact;
import com.qtsurfer.api.client.model.LiveRunDetail;
import com.qtsurfer.api.client.model.LiveRunWithStream;
import com.qtsurfer.api.client.model.LiveInstrumentPage;
import com.qtsurfer.api.client.model.LiveTradePage;
import com.qtsurfer.api.client.model.SignalDeliveryPage;
import com.qtsurfer.api.client.model.LiveSignalPage;
import com.qtsurfer.api.client.model.LiveStreamRevoked;
import com.qtsurfer.api.client.model.LiveStreamUrl;
import com.qtsurfer.api.client.model.PublicLiveListResponse;
import com.qtsurfer.api.client.model.StartLiveRequest;
import com.qtsurfer.api.client.model.SendLiveCommandRequest;
import com.qtsurfer.api.client.model.UpdateLiveParamsRequest;
import com.qtsurfer.api.client.model.UpdateLiveRequest;
import com.qtsurfer.api.client.model.ResultMap;
import com.qtsurfer.api.client.model.StrategySummary;
import com.qtsurfer.api.client.model.StrategyState;
import com.qtsurfer.api.sdk.BacktestOptions;
import com.qtsurfer.api.sdk.BoundedEquityCurve;
import com.qtsurfer.api.sdk.BacktestOutcome;
import com.qtsurfer.api.sdk.BacktestRequest;
import com.qtsurfer.api.sdk.DownloadFormat;
import com.qtsurfer.api.sdk.LivePaperEquityQuery;
import com.qtsurfer.api.sdk.LiveConnection;
import com.qtsurfer.api.sdk.LiveConnectionOptions;
import com.qtsurfer.api.sdk.LiveRunSnapshot;
import com.qtsurfer.api.sdk.LiveSignalsQuery;
import com.qtsurfer.api.sdk.LiveCommandRequestBuilder;
import com.qtsurfer.api.sdk.Strategy;
import com.qtsurfer.api.sdk.Sweep;
import com.qtsurfer.api.sdk.SweepGroup;
import com.qtsurfer.api.sdk.SweepGroupOptions;
import com.qtsurfer.api.sdk.SweepGroupRank;
import com.qtsurfer.api.sdk.SweepGroupRequest;
import com.qtsurfer.api.sdk.SweepOptions;
import com.qtsurfer.api.sdk.SweepRequest;
import com.qtsurfer.api.sdk.UpdateLiveParamsRequestBuilder;
import com.qtsurfer.api.sdk.ValidationOutcome;
import com.qtsurfer.api.sdk.errors.QTSAuthError;
import com.qtsurfer.api.sdk.errors.QTSDownloadError;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSLiveSignalCursorExpiredError;
import com.qtsurfer.api.sdk.internal.ApiCalls;
import com.qtsurfer.api.sdk.internal.ApiClients;
import com.qtsurfer.api.sdk.internal.DatasetUploads;
import com.qtsurfer.api.sdk.internal.LivePageLinks;
import com.qtsurfer.api.sdk.internal.HttpStrategyCompileClient;
import com.qtsurfer.api.sdk.internal.ValidationOutcomes;
import com.qtsurfer.api.sdk.workflows.BacktestWorkflow;
import com.qtsurfer.api.sdk.workflows.SweepWorkflow;

import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Authenticated SDK session.
 *
 * <p>Created by {@link com.qtsurfer.api.sdk.QTSurfer#authenticate(String)} (or the
 * overload that accepts an {@link AuthOptions}). Wraps the underlying
 * api-client, owns a JWT (in memory by default, or in the provided
 * {@link TokenStore}), and transparently re-exchanges the API key for a
 * fresh JWT when a call returns 401.
 *
 * <p>A session can instead take its tokens from a caller-supplied
 * {@link TokenSource} — see {@link #withTokenSource(TokenSource, AuthOptions)}.
 * Everything below applies to both kinds of session; wherever it says the
 * session "re-exchanges" or "mints" a token, a token-source session calls its
 * source instead.
 *
 * <p>Exposes the same workflow surface as {@code QTSurfer}: {@code compile},
 * {@code validateStrategy}, {@code strategyState}, {@code listStrategies},
 * {@code deleteStrategy}, {@code getStrategyCode}, dataset management, {@code backtest},
 * {@code backtestResult}, {@code sweep}, {@code executeSweepGroup}, {@code exchanges},
 * {@code instruments}, {@code tickers}, {@code klines}.
 * Method semantics are unchanged — only the bearer token management differs.
 *
 * <p>Refresh policy: every call first checks the cached token's known
 * {@code expires_in} window and proactively re-exchanges it (same
 * {@code POST /v1/auth/token} call) a short margin before it would expire —
 * a session left idle past an hour mints a new token on the next call
 * instead of sending one already stale. That covers TTL expiry, but not a
 * token invalidated some other way; for that, a 401 from any call routed
 * through the generated api-client (prepare, execute, result polling and
 * standalone result reads, strategy validation and lookup, exchanges,
 * instruments, tickers, klines) <em>and</em> {@code compile} (which talks to
 * its endpoint directly but carries the same {@code ApiException} cause on
 * a 401) triggers one more {@code POST /v1/auth/token} exchange, then the
 * original call is retried once; a second 401 is surfaced to the caller.
 */
public final class AuthenticatedClient {

    static final String APIKEY_ENV_VAR = "QTSURFER_APIKEY";

    /** Fallback TTL when a token response omits {@code expires_in}. */
    private static final long DEFAULT_TTL_SECONDS = 3600;

    /**
     * Refresh this far ahead of the token's known expiry, so the call that
     * triggers a proactive refresh doesn't itself race the token going
     * stale mid-flight.
     */
    private static final Duration REFRESH_SKEW = Duration.ofSeconds(30);

    private final AuthOptions options;
    private final TokenMinter minter;
    private final BacktestWorkflow backtestWorkflow;
    private final SweepWorkflow sweepWorkflow;
    private final ExchangeBinaryDownloads downloads;
    private final ExchangeApi exchangeApi;
    private final StrategyApi strategyApi;
    private final DatasetApi datasetApi;
    private final AccountApi accountApi;
    private final LiveExecutionApi liveExecutionApi;
    private final AtomicReference<AuthTokenResponse> cached = new AtomicReference<>();

    /**
     * When the token in {@link #cached} should be treated as stale, for a
     * token minted by this session via {@link #refresh()}. {@code null}
     * for a token seeded from the {@link TokenStore} instead — its actual
     * remaining TTL is unknown, so it is trusted at face value the same
     * way it always has been (unchanged behavior for that path).
     */
    private final AtomicReference<Instant> expiresAt = new AtomicReference<>();

    AuthenticatedClient(
            AuthOptions options,
            TokenMinter minter,
            BacktestWorkflow backtestWorkflow,
            SweepWorkflow sweepWorkflow,
            ExchangeBinaryDownloads downloads,
            ExchangeApi exchangeApi,
            StrategyApi strategyApi,
            DatasetApi datasetApi,
            AccountApi accountApi,
            LiveExecutionApi liveExecutionApi) {
        this.options = options;
        this.minter = minter;
        this.backtestWorkflow = backtestWorkflow;
        this.sweepWorkflow = sweepWorkflow;
        this.downloads = downloads;
        this.exchangeApi = exchangeApi;
        this.strategyApi = strategyApi;
        this.datasetApi = datasetApi;
        this.accountApi = accountApi;
        this.liveExecutionApi = liveExecutionApi;
    }

    /** Configuration in use by this session. */
    public AuthOptions options() { return options; }

    /** Most recently minted token, or {@code null} if no exchange has happened yet. */
    public AuthTokenResponse token() { return cached.get(); }

    /**
     * Force a fresh JWT exchange via {@code POST /v1/auth/token} — or, for a
     * session created with {@link #withTokenSource(TokenSource, AuthOptions)},
     * a fresh call to its {@link TokenSource}. Bypasses the cache; the
     * returned token is also written to the configured {@link TokenStore}.
     *
     * <p>Synchronized: concurrent refreshes run one after another, never
     * overlapping.
     *
     * @throws QTSAuthError if no token could be obtained
     */
    public synchronized AuthTokenResponse refresh() {
        AuthTokenResponse fresh = minter.mint();
        cached.set(fresh);
        expiresAt.set(computeExpiry(fresh));
        mirror();
        options.store().save(fresh);
        return fresh;
    }

    /**
     * Return the cached token, seeding from the {@link TokenStore} on first
     * use, minting a new one if neither cache nor store hold one, and
     * proactively re-minting one this session already minted once its
     * {@code expires_in} window (minus {@link #REFRESH_SKEW}) has elapsed —
     * so a session idle past that window mints on the next call instead of
     * sending a token the platform will reject.
     */
    public AuthTokenResponse ensureToken() {
        AuthTokenResponse t = cached.get();
        if (t != null) {
            Instant exp = expiresAt.get();
            if (exp == null || Instant.now().isBefore(exp)) {
                return t;
            }
            return refresh();
        }
        AuthTokenResponse stored = options.store().load();
        if (stored != null) {
            cached.set(stored);
            mirror();
            return stored;
        }
        return refresh();
    }

    /** Drop the cached token (in memory and in the store). */
    public void clear() {
        cached.set(null);
        expiresAt.set(null);
        mirror();
        options.store().clear();
    }

    private static Instant computeExpiry(AuthTokenResponse token) {
        Integer seconds = token.getExpiresIn();
        long ttl = (seconds != null && seconds > 0) ? seconds : DEFAULT_TTL_SECONDS;
        Duration window = Duration.ofSeconds(ttl).minus(REFRESH_SKEW);
        if (window.isNegative()) window = Duration.ZERO;
        return Instant.now().plus(window);
    }

    // ---- Workflow surface (mirrors QTSurfer) ----

    /** Equivalent to {@link #compile(String, BacktestOptions)} with {@link BacktestOptions#defaults()}. */
    public CompletableFuture<Strategy> compile(String source) {
        return compile(source, BacktestOptions.defaults());
    }

    /**
     * Compile strategy source into a reusable {@link Strategy} handle.
     *
     * <p>Issues a single synchronous HTTP request; the compile endpoint
     * returns the {@code strategyId} directly, so a failing compile
     * surfaces immediately as
     * {@link com.qtsurfer.api.sdk.errors.QTSStrategyCompileError} rather
     * than on a later poll. A {@code 429} means the platform was holding
     * too many compilations and the source was never judged, so it is safe
     * to retry; any other error status reflects a judgment on the
     * submitted code and will not succeed by retrying alone. Only
     * {@code opts.onProgress()} is used; polling and timeout settings do
     * not apply to this stage.
     *
     * <p>Participates in the session's refresh-on-401 policy the same as
     * every other call — both the proactive TTL check before the request is
     * sent and one retry after a reactive refresh if the platform still
     * returns {@code 401} (the compile endpoint is called directly rather
     * than through the generated client, but its {@code 401} carries the
     * same {@code ApiException} cause so this session recognizes it). One
     * behavior this session normally guarantees does not apply here: token
     * resolution happens synchronously before the request is sent — on a
     * session with no cached or stored token, this call blocks to mint one
     * and throws {@link com.qtsurfer.api.sdk.errors.QTSAuthError} directly
     * rather than through the returned future.
     */
    public CompletableFuture<Strategy> compile(String source, BacktestOptions opts) {
        Objects.requireNonNull(source, "source");
        return withRefreshOn401Async(() -> backtestWorkflow.compile(source, opts));
    }

    /**
     * Convenience overload that compiles {@link BacktestRequest#strategy()}
     * with {@link BacktestOptions#defaults()}, ignoring every other field
     * of the request. See {@link #compile(String, BacktestOptions)}.
     */
    public CompletableFuture<Strategy> compile(BacktestRequest request) {
        Objects.requireNonNull(request, "request");
        return compile(request.strategy(), BacktestOptions.defaults());
    }

    /**
     * Convenience overload that compiles {@link BacktestRequest#strategy()}
     * with the given options, ignoring every other field of the request.
     * See {@link #compile(String, BacktestOptions)}.
     */
    public CompletableFuture<Strategy> compile(BacktestRequest request, BacktestOptions opts) {
        Objects.requireNonNull(request, "request");
        return compile(request.strategy(), opts);
    }

    /**
     * Ask the platform to check that a registered strategy can actually run.
     * The compiled class is instantiated and driven through a bounded
     * synthetic series, so a wiring fault surfaces here instead of at the
     * first backtest. Synchronous — blocks the calling thread for the HTTP
     * round trip. Participates in the session's refresh-on-401 policy: an
     * unauthorized response triggers one token refresh and one retry of this
     * call. Because the call is idempotent, that retry queues nothing extra.
     *
     * <p><strong>Did this call start work, and is there a verdict? Two
     * questions, two answers.</strong> The call is idempotent: it either
     * queues a check, or queues nothing because the current compilation is
     * already accounted for. The returned {@link ValidationOutcome} says
     * which — {@link ValidationOutcome.Queued} for the first,
     * {@link ValidationOutcome.NotQueued} for the second.
     *
     * <p><strong>{@code NotQueued} does not mean a verdict exists.</strong>
     * The {@link StrategyState} it carries can itself be {@code pending} — a
     * check queued by an earlier call, possibly from another process, that
     * has not answered yet. So a caller that wants a verdict has to read one
     * either way:
     *
     * <ul>
     *   <li>{@link ValidationOutcome#queued()} — did <em>this</em> call start
     *       a check?</li>
     *   <li>{@link StrategyState#getValidation()} — is there a verdict right
     *       now? {@code passed} or {@code failed} is terminal;
     *       {@code pending} is not, so poll {@link #strategyState(String)}
     *       until it leaves {@code pending}.</li>
     * </ul>
     *
     * <p>Polling needs its own deadline. A queued check can go unreported for
     * far longer than one takes — the platform reports that as
     * {@link StrategyState#getValidationStalled()} — so {@code pending} is
     * not guaranteed to resolve, and a caller that waits without a timeout
     * can wait indefinitely. A stall disproves nothing about the strategy;
     * the check simply has not run. This SDK ships no polling helper.
     *
     * <p><strong>{@code passed} does not mean the strategy is correct.</strong>
     * It means the class loaded and survived the first event of a short
     * synthetic run — a floor, not a guarantee, and not a statement that the
     * strategy is safe to run. When
     * {@link StrategyState#getDryRunIncomplete()} is true the check did not
     * even finish its budget, so the floor is lower still and an empty
     * {@link StrategyState#getNotices()} list is not a clean bill of health.
     *
     * @param strategyId id of a registered strategy, as returned by
     *                   {@link #compile(String)}
     * @return whether this call queued a check, and — when it did not — the
     *         state the platform holds
     * @throws QTSError on HTTP 4xx/5xx (including {@code 404} when no such
     *                  strategy is registered for this caller) or transport
     *                  failure
     */
    public ValidationOutcome validateStrategy(String strategyId) {
        Objects.requireNonNull(strategyId, "strategyId");
        return withRefreshOn401(() -> {
            try {
                return ValidationOutcomes.of(
                        strategyId, strategyApi.validateStrategyWithHttpInfo(strategyId));
            } catch (ApiException e) {
                throw new QTSError("validateStrategy call failed: " + describe(e), e);
            }
        });
    }

    /**
     * Fetch what the platform knows about a registered strategy: that it
     * compiled, what market data the compiled class needs, and what
     * validating it found. Synchronous — blocks the calling thread for the
     * HTTP round trip. Participates in the session's refresh-on-401 policy:
     * an unauthorized response triggers one token refresh and one retry of
     * this call.
     *
     * <p>Resolves to the api-client's {@link StrategyState} record — the
     * platform's view of the strategy — not to the SDK's {@link Strategy}
     * handle that {@link #compile(String)} produces.
     *
     * <p>This is the endpoint to poll while a check is outstanding, whether
     * {@link #validateStrategy(String)} queued it or reported that one was
     * already accounted for. See that method for what a verdict does and does
     * not mean, and for why a polling loop needs its own deadline.
     *
     * <p>A verdict describes the bytecode that produced it, and recompiling
     * supersedes it: when {@link StrategyState#getCompiledAt()} is later than
     * {@link StrategyState#getValidatedAt()}, the recorded verdict was reached
     * against a compilation that is no longer what would run, and
     * {@link #validateStrategy(String)} can be called again to refresh it.
     *
     * <p>A {@code 404} means exactly one thing — no such registered strategy
     * for this caller. It is never a stale or expired answer; registration and
     * verdict are stored durably, not cached.
     *
     * @param strategyId id of a registered strategy, as returned by
     *                   {@link #compile(String)}
     * @return the platform's record of the strategy
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public StrategyState getStrategyState(String strategyId) {
        Objects.requireNonNull(strategyId, "strategyId");
        return withRefreshOn401(() -> {
            try {
                return strategyApi.getStrategy(strategyId);
            } catch (ApiException e) {
                throw new QTSError("strategyState call failed: " + describe(e), e);
            }
        });
    }

    /** @deprecated Use {@link #getStrategyState(String)}. */
    @Deprecated(forRemoval = false)
    public StrategyState strategyState(String strategyId) { return getStrategyState(strategyId); }

    /**
     * List every strategy registered under this account and not since
     * deleted, most recently compiled first. Synchronous — blocks the
     * calling thread for the HTTP round trip. Participates in the
     * session's refresh-on-401 policy: an unauthorized response triggers
     * one token refresh and one retry of this call.
     *
     * <p>Deliberately cheaper than reading each strategy individually: each
     * entry carries the same {@code compiledAt} / {@code requiredSources}
     * provenance {@link #strategyState(String)} does, but not validation
     * state, so listing stays cheap no matter how many strategies exist.
     * Check a specific strategy's validation with
     * {@link #strategyState(String)}.
     *
     * <p>Never fails with a {@code 404} — an empty list means the caller has
     * no registered strategies, not that the resource is missing.
     *
     * @return the caller's registered strategies
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public List<StrategySummary> getStrategies() {
        return getStrategies(false);
    }

    /**
     * List registered strategies, optionally including deleted entries.
     * @param includeDeleted {@code true} to include deleted strategies and their deletion timestamps
     * @return the caller's strategies in newest-first order
     */
    public List<StrategySummary> getStrategies(boolean includeDeleted) {
        return withRefreshOn401(() -> {
            try {
                return strategyApi.listStrategies(includeDeleted).getStrategies();
            } catch (ApiException e) {
                throw new QTSError("listStrategies call failed: " + describe(e), e);
            }
        });
    }

    /** @deprecated Use {@link #getStrategies()}. */
    @Deprecated(forRemoval = false)
    public List<StrategySummary> listStrategies() { return getStrategies(); }

    /** @deprecated Use {@link #getStrategies(boolean)}. */
    @Deprecated(forRemoval = false)
    public List<StrategySummary> listStrategies(boolean includeDeleted) { return getStrategies(includeDeleted); }

    /**
     * Release a registered strategy: removes it from both
     * {@link #strategyState(String)} and {@link #listStrategies()}.
     * Synchronous — blocks the calling thread for the HTTP round trip.
     * Participates in the session's refresh-on-401 policy: an unauthorized
     * response triggers one token refresh and one retry of this call.
     *
     * <p><strong>Not undone by recompiling the same source.</strong>
     * Submitting identical source to {@link #compile(String)} afterward
     * registers a brand-new strategy with a brand-new id — it does not
     * "undelete" this one.
     *
     * <p><strong>History is untouched.</strong> Backtests already run
     * against this strategy are completely unaffected by deleting it.
     * Deletion only stops the strategy counting against the account and
     * stops future validation or re-run under this id.
     *
     * <p><strong>Scoped to the caller's own registration.</strong> If this
     * id was copied from someone else's strategy (a shared/marketplace
     * listing), deleting it here never affects their copy, or anyone
     * else's copy of the same source.
     *
     * @param strategyId id of a registered strategy, as returned by
     *                   {@link #compile(String)}
     * @throws QTSError on HTTP 4xx/5xx (including {@code 404} when no such
     *                  strategy is registered for this caller) or transport
     *                  failure
     */
    public void deleteStrategy(String strategyId) {
        Objects.requireNonNull(strategyId, "strategyId");
        withRefreshOn401(() -> {
            try {
                strategyApi.deleteStrategy(strategyId);
                return null;
            } catch (ApiException e) {
                throw new QTSError("deleteStrategy call failed: " + describe(e), e);
            }
        });
    }

    /**
     * Fetch the exact source last submitted for a registered strategy id —
     * the same text {@link #compile(String)} derived {@code strategyId}
     * from, whitespace and comments included. Synchronous — blocks the
     * calling thread for the HTTP round trip. Participates in the
     * session's refresh-on-401 policy: an unauthorized response triggers
     * one token refresh and one retry of this call.
     *
     * <p><strong>A {@code 404} here covers two different situations, and
     * deliberately does not distinguish them:</strong> the id was never
     * registered by this caller, or it resolves only through a
     * shared/marketplace reference that carries no source of its own. Both
     * mean the same thing from this call's point of view — nothing to
     * return — so both raise the same way.
     *
     * @param strategyId id of a registered strategy, as returned by
     *                   {@link #compile(String)}
     * @return the raw strategy source last registered for this id
     * @throws QTSError on HTTP 4xx/5xx (including the {@code 404} above) or
     *                  transport failure
     */
    public String getStrategyCode(String strategyId) {
        Objects.requireNonNull(strategyId, "strategyId");
        return withRefreshOn401(() -> {
            try {
                return strategyApi.getStrategyCode(strategyId).getCode();
            } catch (ApiException e) {
                throw new QTSError("getStrategyCode call failed: " + describe(e), e);
            }
        });
    }

    /** Equivalent to {@link #backtest(BacktestRequest, BacktestOptions)} with {@link BacktestOptions#defaults()}. */
    public CompletableFuture<ResultMap> executeBacktest(BacktestRequest request) {
        return executeBacktest(request, BacktestOptions.defaults());
    }

    /**
     * Run the full compile → prepare → execute pipeline and resolve once
     * the run reaches a terminal state (completed, failed, or canceled).
     * The returned future completes exceptionally with
     * {@link com.qtsurfer.api.sdk.errors.QTSStrategyCompileError} if
     * compilation fails, {@link com.qtsurfer.api.sdk.errors.QTSPreparationError}
     * if data preparation fails, {@link com.qtsurfer.api.sdk.errors.QTSExecutionError}
     * if execution fails, or {@link com.qtsurfer.api.sdk.errors.QTSTimeoutError}
     * if a stage exceeds its configured timeout.
     *
     * <p>A {@code 401} at any stage — including compile, see
     * {@link #compile(String, BacktestOptions)} — triggers one token
     * refresh and then restarts the <em>entire</em> pipeline from compile,
     * not just the stage that failed.
     *
     * <p>This call resolves the session's token synchronously before
     * scheduling any async work: on a session with no cached or stored
     * token, it blocks to mint one and throws
     * {@link com.qtsurfer.api.sdk.errors.QTSAuthError} directly (not
     * through the returned future) if that mint fails.
     *
     * @param opts tuning knobs (poll interval, timeout, progress callback)
     *             applied to every stage of the pipeline
     */
    public CompletableFuture<ResultMap> executeBacktest(BacktestRequest request, BacktestOptions opts) {
        Objects.requireNonNull(request, "request");
        return withRefreshOn401Async(() -> backtestWorkflow.runFull(request, opts));
    }

    /** @deprecated Use {@link #executeBacktest(BacktestRequest)}. */
    @Deprecated(forRemoval = false)
    public CompletableFuture<ResultMap> backtest(BacktestRequest request) { return executeBacktest(request); }

    /** @deprecated Use {@link #executeBacktest(BacktestRequest, BacktestOptions)}. */
    @Deprecated(forRemoval = false)
    public CompletableFuture<ResultMap> backtest(BacktestRequest request, BacktestOptions opts) {
        return executeBacktest(request, opts);
    }

    /**
     * Read what the platform holds for a backtest run, addressed by the
     * exchange it ran on and the id of its execute job. Synchronous — blocks
     * the calling thread for the HTTP round trip. Participates in the
     * session's refresh-on-401 policy: an unauthorized response triggers one
     * token refresh and one retry of this call. The call only reads, so that
     * retry starts nothing extra.
     *
     * <p><strong>The run does not have to be one this session started.</strong>
     * Every other route to a run's numbers in this SDK goes through the handle
     * {@link #backtest(BacktestRequest)} or
     * {@link Strategy#backtest(BacktestRequest)} hands back, and that handle
     * only exists in the process that submitted the run. A job id that arrived
     * from anywhere else — another client, another session, this one before a
     * restart — has no handle behind it, and this is how to ask the platform
     * about it directly. It compiles nothing, prepares nothing, submits
     * nothing, and starts no second run.
     *
     * <p><strong>A run that ended badly is an answer, not a failure of this
     * call.</strong> The {@link BacktestOutcome} handed back says which of
     * four things the platform is reporting — the run finished, it failed, it
     * was cancelled, or it is still going and has nothing final to say yet.
     * Only a job the platform does not recognise for this caller raises, as a
     * {@code 404}. That is a deliberate departure from
     * {@link com.qtsurfer.api.sdk.Backtest#await()}, which completes
     * exceptionally on a failed or aborted run: a caller waiting for a result
     * it asked for is not getting one, whereas a caller asking what happened
     * to a job is.
     *
     * <p>Waiting for a run to finish remains
     * {@link com.qtsurfer.api.sdk.Backtest#await()}'s job, on the process that
     * started it. This does not poll — it is a snapshot, and
     * {@link BacktestOutcome.InProgress} means ask again later.
     *
     * <p><strong>{@code exchangeId} is required and cannot be guessed.</strong>
     * A run's result is addressed under the exchange it was submitted against,
     * so a job id on its own does not identify the resource and there is
     * nothing sensible to default the exchange to. An id carried to the wrong
     * exchange does not name the same run.
     *
     * @param exchangeId exchange the run was submitted against (e.g. {@code "binance"})
     * @param jobId      id of the execute job, as carried by
     *                   {@link com.qtsurfer.api.sdk.Backtest#id()} on the
     *                   process that submitted it
     * @throws QTSError on HTTP 4xx/5xx (including the {@code 404} above) or
     *                  transport failure
     */
    public BacktestOutcome getBacktestResult(String exchangeId, String jobId) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        Objects.requireNonNull(jobId, "jobId");
        return withRefreshOn401(() -> backtestWorkflow.readResult(exchangeId, jobId));
    }

    /**
     * {@link #getBacktestResult(String, String)} for a run of the given data type. A run is addressed
     * by its exchange, its type and its job id, so a kline run is not found under the ticker route
     * the two-argument form reads.
     *
     * @param exchangeId exchange the run was submitted against
     * @param type       {@link DataSourceType#TICKER} or {@link DataSourceType#KLINE}, as the run was submitted
     * @param jobId      id of the execute job
     */
    public BacktestOutcome getBacktestResult(String exchangeId, DataSourceType type, String jobId) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(jobId, "jobId");
        return withRefreshOn401(() -> backtestWorkflow.readResult(exchangeId, type, jobId));
    }

    /** @deprecated Use {@link #getBacktestResult(String, String)}. */
    @Deprecated(forRemoval = false)
    public BacktestOutcome backtestResult(String exchangeId, String jobId) {
        return getBacktestResult(exchangeId, jobId);
    }

    /** Equivalent to {@link #sweep(SweepRequest, SweepOptions)} with {@link SweepOptions#defaults()}.
     *
     * @param request the grid, the instrument, and the window
     * @return the handle, once the platform has accepted the sweep
     */
    public CompletableFuture<Sweep> sweep(SweepRequest request) {
        return sweep(request, SweepOptions.defaults());
    }

    /**
     * Compile and prepare as for a sweep, then check its cost and offsets without submitting it.
     * A successful validation reports the prospective work. Capacity is checked at submission.
     */
    public CompletableFuture<SweepValidation> validateSweep(SweepRequest request, SweepOptions options) {
        return withRefreshOn401Async(() -> sweepWorkflow.validate(request, options));
    }

    /** Read retained backtest, sweep and sweep-group history. */
    public BacktestList getBacktests(BacktestHistoryQuery query) {
        return withRefreshOn401(() -> sweepWorkflow.getBacktests(query));
    }

    /** Check the prospective work and offsets of a group without submitting it. */
    public CompletableFuture<SweepGroupValidation> validateSweepGroup(SweepGroupRequest request) {
        return withRefreshOn401Async(() -> sweepWorkflow.validateGroup(request));
    }

    /**
     * Run the full compile → prepare → executeSweep pipeline and resolve once
     * the platform has accepted the sweep, handing back a {@link Sweep} that
     * keeps polling the leaderboard in the background. See
     * {@link com.qtsurfer.api.sdk.QTSurfer#sweep(SweepRequest, SweepOptions)}
     * for why the sweep is one call rather than composable stages, and
     * {@link Sweep#await()} for how to read what it found.
     *
     * <p>A {@code 401} during compile (see
     * {@link #compile(String, BacktestOptions)}), prepare, or submission
     * triggers one token refresh and then restarts the <em>entire</em>
     * pipeline from compile — not just the stage that failed. One limit is
     * worth knowing: this does not cover the background leaderboard poll,
     * which starts after this future has already resolved and surfaces on
     * {@link Sweep#await()} instead. The handle-scoped
     * {@link Sweep#sensitivity()} and {@link Sweep#cancel()} sit outside the
     * policy for the same reason.
     *
     * <p>This call resolves the session's token synchronously before
     * scheduling any async work: on a session with no cached or stored token,
     * it blocks to mint one and throws
     * {@link com.qtsurfer.api.sdk.errors.QTSAuthError} directly (not through
     * the returned future) if that mint fails.
     *
     * @param request the grid, the instrument, and the window
     * @param opts    tuning knobs (poll interval, timeout, progress callback,
     *                leaderboard ordering) applied to every stage of the pipeline
     * @return the handle, once the platform has accepted the sweep
     */
    public CompletableFuture<Sweep> sweep(SweepRequest request, SweepOptions opts) {
        Objects.requireNonNull(request, "request");
        return withRefreshOn401Async(() -> sweepWorkflow.submit(request, opts));
    }

    /**
     * Equivalent to {@link #executeSweepGroup(SweepGroupRequest, SweepGroupOptions)} with
     * {@link SweepGroupOptions#defaults()}.
     *
     * @param request the datasets and the grid
     * @return the handle, once the platform has accepted the group
     */
    public CompletableFuture<SweepGroup> executeSweepGroup(SweepGroupRequest request) {
        return executeSweepGroup(request, SweepGroupOptions.defaults());
    }

    /**
     * Run one parameter sweep over several of your own datasets and resolve once the platform has
     * accepted the group, handing back a {@link SweepGroup} that keeps polling the leaderboard in
     * the background. See
     * {@link com.qtsurfer.api.sdk.QTSurfer#executeSweepGroup(SweepGroupRequest, SweepGroupOptions)}
     * for the workflow, the errors, and why a group is not prepared beforehand, and
     * {@link SweepGroup#await()} for how to read what it found.
     *
     * <p>A {@code 401} during compile (see {@link #compile(String, BacktestOptions)}) or submission
     * triggers one token refresh and then restarts the <em>entire</em> pipeline from compile, not
     * just the stage that failed. One limit is worth knowing: this does not cover the background
     * leaderboard poll, which starts after this future has already resolved and surfaces on
     * {@link SweepGroup#await()} instead. The handle-scoped {@link SweepGroup#getResult(SweepGroupRank)}
     * and {@link SweepGroup#cancel()} sit outside the policy for the same reason.
     *
     * <p>This call resolves the session's token synchronously before scheduling any async work: on
     * a session with no cached or stored token, it blocks to mint one and throws
     * {@link com.qtsurfer.api.sdk.errors.QTSAuthError} directly (not through the returned future)
     * if that mint fails.
     *
     * @param request the datasets and the grid
     * @param opts    tuning knobs (poll interval, timeout, progress callback, leaderboard order)
     *                applied to the execute stage; {@code null} takes
     *                {@link SweepGroupOptions#defaults()}
     * @return the handle, once the platform has accepted the group
     */
    public CompletableFuture<SweepGroup> executeSweepGroup(SweepGroupRequest request, SweepGroupOptions opts) {
        Objects.requireNonNull(request, "request");
        return withRefreshOn401Async(() -> sweepWorkflow.submitGroup(request, opts));
    }

    /**
     * Read a retained sweep trial's equity curve with one refresh-on-401 retry.
     *
     * <p>Pass {@code null} for a transform argument to inherit that sweep's submission default.
     * The returned {@code meta} says whether points use {@code ARRAY} or {@code SHORT} output;
     * do not infer that from the requested mode.
     *
     * @param exchangeId exchange that owns the sweep
     * @param requestId prepared-dataset identifier from {@link Sweep#requestId()}
     * @param sweepId sweep identifier from {@link Sweep#id()}
     * @param runIx trial index to read
     * @param outMode requested point representation, or {@code null} for the sweep default
     * @param resample maximum point count, or {@code null} for the sweep default
     * @param differential whether to delta-encode points, or {@code null} for the sweep default
     * @return the retained curve with authoritative response metadata
     * @throws QTSError if the sweep/trial is unknown, its curve was not retained, or the request fails
     */
    public EquityCurveResult getSweepRunEquityCurve(
            String exchangeId, String requestId, String sweepId, int runIx,
            EquityCurveOutMode outMode, Integer resample, Boolean differential) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(sweepId, "sweepId");
        return withRefreshOn401(() -> backtestWorkflow.getSweepRunEquityCurve(
                exchangeId, requestId, sweepId, runIx, outMode, resample, differential));
    }

    /** {@link #getSweepRunEquityCurve(String, String, String, int, EquityCurveOutMode, Integer, Boolean)} for a sweep of the given data type. */
    public EquityCurveResult getSweepRunEquityCurve(
            String exchangeId, DataSourceType type, String requestId, String sweepId, int runIx,
            EquityCurveOutMode outMode, Integer resample, Boolean differential) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(sweepId, "sweepId");
        return withRefreshOn401(() -> backtestWorkflow.getSweepRunEquityCurve(
                exchangeId, type, requestId, sweepId, runIx, outMode, resample, differential));
    }

    /** {@link #getBoundedSweepRunEquityCurve(String, String, String, int, Integer)} for a sweep of the given data type. */
    public BoundedEquityCurve getBoundedSweepRunEquityCurve(
            String exchangeId, DataSourceType type, String requestId, String sweepId, int runIx, Integer maxResample) {
        int limit = maxResample == null ? BoundedEquityCurve.DEFAULT_MAX_RESAMPLE : maxResample;
        BoundedEquityCurve.validateMaxResample(limit);
        return BoundedEquityCurve.decode(getSweepRunEquityCurve(
                exchangeId, type, requestId, sweepId, runIx, EquityCurveOutMode.SHORT, limit, true), limit);
    }

    /** Read a retained sweep curve as normalized absolute points with a bounded server request. */
    public BoundedEquityCurve getBoundedSweepRunEquityCurve(
            String exchangeId, String requestId, String sweepId, int runIx, Integer maxResample) {
        int limit = maxResample == null ? BoundedEquityCurve.DEFAULT_MAX_RESAMPLE : maxResample;
        BoundedEquityCurve.validateMaxResample(limit);
        return BoundedEquityCurve.decode(withRefreshOn401(() -> backtestWorkflow.getSweepRunEquityCurve(
                exchangeId, requestId, sweepId, runIx, EquityCurveOutMode.SHORT, limit, true)), limit);
    }

    /** Create a dataset and its first presigned upload session. */
    public DatasetCreated createDataset(CreateDatasetRequest request) {
        Objects.requireNonNull(request, "request");
        return withRefreshOn401(() -> callDataset(() -> datasetApi.createDataset(request), "createDataset"));
    }

    /** Start an external-history import into a new dataset. */
    public DatasetImportCreated importDataset(DatasetImportRequest request) {
        Objects.requireNonNull(request, "request");
        return withRefreshOn401(() -> callDataset(() -> datasetApi.importDataset(request), "importDataset"));
    }

    /** Read the fetch and ingest state for one external-history import. */
    public DatasetImportState getDatasetImport(String datasetId, String importId) {
        Objects.requireNonNull(datasetId, "datasetId");
        Objects.requireNonNull(importId, "importId");
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.getDatasetImport(datasetId, importId), "datasetImport"));
    }

    /** List the caller's non-deleted datasets, newest first. */
    public List<Dataset> getDatasets() {
        return getDatasets(false);
    }

    /**
     * List datasets, optionally including deleted entries and their deletion timestamps.
     * @param includeDeleted {@code true} to include deleted datasets and their deletion timestamps
     * @return the caller's datasets in newest-first order
     */
    public List<Dataset> getDatasets(boolean includeDeleted) {
        return getDatasets(includeDeleted, null);
    }

    /**
     * List datasets, optionally filtered by collection.
     *
     * @param includeDeleted whether to include soft-deleted datasets
     * @param collectionId a collection ID, {@code "none"} for root datasets, or {@code null} for all
     * @return matching datasets
     */
    public List<Dataset> getDatasets(boolean includeDeleted, String collectionId) {
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.listDatasets(includeDeleted, collectionId).getDatasets(), "listDatasets"));
    }

    /** Move a dataset to a collection or to the root when {@code collectionId} is {@code null}. */
    public DatasetWithLinks moveDataset(String datasetId, String collectionId) {
        Objects.requireNonNull(datasetId, "datasetId");
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.moveDataset(datasetId, new DatasetMoveRequest().collectionId(collectionId)), "moveDataset"));
    }

    /** Create an empty dataset collection. */
    public Collection createCollection(CollectionCreateRequest request) {
        Objects.requireNonNull(request, "request");
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.createCollection(request), "createCollection"));
    }

    /** List all dataset collections in name order. */
    public List<Collection> getCollections() {
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.listCollections().getCollections(), "getCollections"));
    }

    /** Read one dataset collection and its dataset counts. */
    public Collection getCollection(String collectionId) {
        Objects.requireNonNull(collectionId, "collectionId");
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.getCollection(collectionId), "getCollection"));
    }

    /** Rename a collection or update its description. */
    public Collection updateCollection(String collectionId, CollectionUpdateRequest request) {
        Objects.requireNonNull(collectionId, "collectionId");
        Objects.requireNonNull(request, "request");
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.updateCollection(collectionId, request), "updateCollection"));
    }

    /** Delete a collection and move its datasets to the root. */
    public CollectionDeleted deleteCollection(String collectionId) {
        Objects.requireNonNull(collectionId, "collectionId");
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.deleteCollection(collectionId), "deleteCollection"));
    }

    /** @deprecated Use {@link #getDatasets()}. */
    @Deprecated(forRemoval = false)
    public List<Dataset> listDatasets() { return getDatasets(); }

    /** @deprecated Use {@link #getDatasets(boolean)}. */
    @Deprecated(forRemoval = false)
    public List<Dataset> listDatasets(boolean includeDeleted) { return getDatasets(includeDeleted); }

    /** Read one dataset and its self link. */
    public DatasetWithLinks getDataset(String datasetId) {
        Objects.requireNonNull(datasetId, "datasetId");
        return withRefreshOn401(() -> callDataset(() -> datasetApi.getDataset(datasetId), "dataset"));
    }

    /** @deprecated Use {@link #getDataset(String)}. */
    @Deprecated(forRemoval = false)
    public DatasetWithLinks dataset(String datasetId) { return getDataset(datasetId); }

    /** Soft-delete a dataset. Existing runs against it are unaffected. */
    public void deleteDataset(String datasetId) {
        Objects.requireNonNull(datasetId, "datasetId");
        withRefreshOn401(() -> {
            callDataset(() -> { datasetApi.deleteDataset(datasetId); return null; }, "deleteDataset");
            return null;
        });
    }

    /** Mark a completed presigned upload ready for ingestion and return its ingest job id. */
    public FinalizeDatasetUpload202Response finalizeDatasetUpload(String datasetId, String uploadId) {
        Objects.requireNonNull(datasetId, "datasetId");
        Objects.requireNonNull(uploadId, "uploadId");
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.finalizeDatasetUpload(datasetId, uploadId), "finalizeDatasetUpload"));
    }

    /** Read an upload's ingest state after it has been finalized. */
    public DatasetUploadState getDatasetUpload(String datasetId, String uploadId) {
        Objects.requireNonNull(datasetId, "datasetId");
        Objects.requireNonNull(uploadId, "uploadId");
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.getDatasetUpload(datasetId, uploadId), "datasetUpload"));
    }

    /** @deprecated Use {@link #getDatasetUpload(String, String)}. */
    @Deprecated(forRemoval = false)
    public DatasetUploadState datasetUpload(String datasetId, String uploadId) {
        return getDatasetUpload(datasetId, uploadId);
    }

    /**
     * Open or recover the pending upload session for an existing dataset.
     *
     * @param datasetId dataset that will receive the next version
     * @return presigned upload session to pass to {@link #uploadDatasetFile(DatasetUploadSession, Path)}
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public DatasetUploadSession openDatasetUpload(String datasetId) {
        Objects.requireNonNull(datasetId, "datasetId");
        return withRefreshOn401(() -> callDataset(
                () -> datasetApi.openDatasetUpload(datasetId), "openDatasetUpload"));
    }

    /** Read public plan limits, in ascending plan order. */
    public PlanList getPlans() {
        return getPlans(null).data();
    }

    /** Read plan limits conditionally using the ETag of an earlier answer. */
    public PlanSnapshot getPlans(String ifNoneMatch) {
        return Plans.read(accountApi, ifNoneMatch);
    }

    /** Read the authenticated account's tier and limits. */
    public Account getAccount() {
        return withRefreshOn401(() -> callDataset(accountApi::getAccount, "getAccount"));
    }

    /** Read current account storage consumption, including retained signals. */
    public AccountUsage getAccountUsage() {
        return withRefreshOn401(() -> callDataset(accountApi::getAccountUsage, "getAccountUsage"));
    }

    /** Start a compiled strategy's live run, optionally returning its secret plain-stream URL. */
    public LiveRunWithStream startLive(String strategyId, StartLiveRequest request) {
        Objects.requireNonNull(strategyId, "strategyId");
        Objects.requireNonNull(request, "request");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.startLive(strategyId, request), "startLive"));
    }

    /**
     * Attach a market-data source to a live run without stopping it.
     *
     * <p>The response confirms acceptance only. Inspect {@link #getLiveRun(String)} until the
     * attachment reaches {@code ATTACHED} or {@code REFUSED}. This request participates in the
     * session's refresh-on-401 policy.
     *
     * @param runId the caller-owned live run
     * @param request source, optional warmup, and optional idempotency reference
     * @return the accepted attachment and its effective market position
     */
    public LiveAttachmentAccepted attachLiveSource(String runId, AttachLiveSourceRequest request) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(request, "request");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.attachLiveSource(runId, request), "attachLiveSource"));
    }

    /**
     * Detach a source from a live run without stopping it.
     *
     * <p>The accepted state is normally {@code DETACHING}; inspect {@link #getLiveRun(String)}
     * to confirm {@code DETACHED}. Detaching the last source leaves the run waiting for another
     * source. This request participates in the session's refresh-on-401 policy.
     *
     * @param runId the caller-owned live run
     * @param attachmentId attachment returned by {@link #attachLiveSource(String, AttachLiveSourceRequest)}
     * @return the accepted detach and its effective market position
     */
    public LiveAttachmentAccepted detachLiveSource(String runId, String attachmentId) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(attachmentId, "attachmentId");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.detachLiveSource(runId, attachmentId), "detachLiveSource"));
    }

    /** Read simulated accounts, open positions, and KPIs for a paper-enabled run. */
    public LivePaper getLiveRunPaper(String runId) {
        return getLiveRunPaper(runId, null).data();
    }

    /** Read one page of a run's paper-equity history. */
    public LivePaperEquityCurve getLiveRunPaperEquity(String runId, LivePaperEquityQuery query) {
        return getLiveRunPaperEquity(runId, query, null).data();
    }

    /** Get a run's paper snapshot, using the previous ETag when available. */
    public PaperSnapshot<LivePaper> getLiveRunPaper(String runId, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> PaperReads.read("getLiveRunPaper", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperWithHttpInfo(runId, ifNoneMatch)));
    }

    /** Read one equity curve, using the previous ETag when available. */
    public PaperSnapshot<LivePaperEquityCurve> getLiveRunPaperEquity(String runId, LivePaperEquityQuery query, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> PaperReads.read("getLiveRunPaperEquity", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperEquityWithHttpInfo(
                        runId, ifNoneMatch, query.currency(), null, query.instrument(), value(query.measure()),
                        query.sinceMs(), query.outMode(), query.resample(), query.differential(), query.limit(), query.cursor()), GetLiveRunPaperEquity200Response::getLivePaperEquityCurve));
    }

    /** Read all requested instrument curves in one response. */
    public PaperSnapshot<LivePaperEquityCurves> getLiveRunPaperEquityCurves(String runId, List<String> instruments, String ifNoneMatch) {
        return getLiveRunPaperEquityCurves(runId, instruments, LivePaperEquityQuery.builder().build(), ifNoneMatch);
    }

    /** Read several curves with one common measure and shape. Paging and a single instrument do not apply. */
    public PaperSnapshot<LivePaperEquityCurves> getLiveRunPaperEquityCurves(
            String runId, List<String> instruments, LivePaperEquityQuery query, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        if (query.instrument() != null || query.limit() != null || query.cursor() != null) {
            throw new IllegalArgumentException("Multi-instrument curves do not accept instrument, limit, or cursor");
        }
        if (instruments.isEmpty()) throw new IllegalArgumentException("instruments must not be empty");
        return withRefreshOn401(() -> PaperReads.read("getLiveRunPaperEquityCurves", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperEquityWithHttpInfo(
                        runId, ifNoneMatch, query.currency(), String.join(",", instruments), null, value(query.measure()),
                        query.sinceMs(), query.outMode(), query.resample(), query.differential(), null, null), GetLiveRunPaperEquity200Response::getLivePaperEquityCurves));
    }

    /** Read paper totals in their respective quote currencies. */
    public PaperSnapshot<LivePaperSummary> getLiveRunPaperSummary(String runId, String windows, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> PaperReads.read("getLiveRunPaperSummary", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperSummaryWithHttpInfo(runId, ifNoneMatch, windows)));
    }

    /** Read a page of a run's paper instruments. */
    public PaperSnapshot<LivePaperInstrumentList> getLiveRunPaperInstruments(String runId, PaperInstrumentsQuery query, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> PaperReads.read("getLiveRunPaperInstruments", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperInstrumentsWithHttpInfo(
                        runId, ifNoneMatch, query.sort(), query.order(), query.currency(), query.instrument(),
                        query.open(), query.minTrades(), query.windows(), query.limit(), query.cursor())));
    }

    /** Read realized PnL and trading outcomes by interval. */
    public PaperSnapshot<LivePaperPnl> getLiveRunPaperPnl(String runId, String interval, Long sinceMs, Long untilMs, String currency,
            String instrument, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> PaperReads.read("getLiveRunPaperPnl", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperPnlWithHttpInfo(runId, ifNoneMatch, interval, sinceMs, untilMs, currency, instrument)));
    }

    /** Read paper totals across runs by run, strategy, or instrument. */
    public PaperSnapshot<LivePaperRunsSummary> getLivePaperRunsSummary(String groupBy, PaperRunsQuery query, String ifNoneMatch) {
        return withRefreshOn401(() -> PaperReads.read("getLivePaperRunsSummary", ifNoneMatch,
                () -> liveExecutionApi.getLivePaperRunsSummaryWithHttpInfo(
                        ifNoneMatch, groupBy, query.runId(), query.strategyId(), query.state(),
                        query.sinceMs(), query.currency(), query.limit(), query.cursor())));
    }

    /** Read a page of paper accounts across owned runs. */
    public PaperSnapshot<LivePaperAccountList> getLivePaperAccounts(PaperRunsQuery query, String ifNoneMatch) {
        return withRefreshOn401(() -> PaperReads.read("getLivePaperAccounts", ifNoneMatch,
                () -> liveExecutionApi.getLivePaperAccountsWithHttpInfo(
                        ifNoneMatch, query.runId(), query.strategyId(), query.state(), query.sinceMs(),
                        query.currency(), query.limit(), query.cursor())));
    }

    /** Read aggregate paper curves or a page of per-account curves. */
    public PaperSnapshot<LivePaperCurvesAcrossRuns> getLivePaperCurvesAcrossRuns(PaperCurvesQuery query, String ifNoneMatch) {
        PaperRunsQuery runs = query.runs();
        return withRefreshOn401(() -> PaperReads.read("getLivePaperCurvesAcrossRuns", ifNoneMatch,
                () -> liveExecutionApi.getLivePaperCurvesAcrossRunsWithHttpInfo(
                        ifNoneMatch, query.groupBy(), runs.runId(), runs.strategyId(), runs.state(), runs.sinceMs(),
                        runs.currency(), query.interval(), query.fromMs(), query.untilMs(), query.points(),
                        runs.limit(), runs.cursor())));
    }

    /** Read the recorded signal files for a live attachment. */
    public LiveAttachmentSignals getLiveAttachmentSignals(String runId, String attachmentId) {
        return withRefreshOn401(() -> callDataset(() -> liveExecutionApi.getLiveAttachmentSignals(runId, attachmentId), "getLiveAttachmentSignals"));
    }

    /** Remove recorded signal files for a live attachment. */
    public LiveAttachmentSignals deleteLiveAttachmentSignals(String runId, String attachmentId) {
        return withRefreshOn401(() -> callDataset(() -> liveExecutionApi.deleteLiveAttachmentSignals(runId, attachmentId), "deleteLiveAttachmentSignals"));
    }

    /** Read a page of listing events subject to the account's plan delay. */
    public ExchangeListingPage getExchangeListings(String exchangeId, MarketListingsQuery query) {
        return withRefreshOn401(() -> callDataset(() -> exchangeApi.listExchangeListings(exchangeId, query.segment(), query.kind(),
                    query.symbol(), query.sinceMs(), query.cursor(), query.limit()), "getExchangeListings"));
    }

    /** Continue a paper-equity page while preserving its filters. */
    public Optional<LivePaperEquityCurve> getNextLiveRunPaperEquity(
            String runId, LivePaperEquityCurve page) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(page, "page");
        String href = page.getLinks() == null || page.getLinks().getNext() == null
                ? null : page.getLinks().getNext().getHref();
        if (href == null) return Optional.empty();
        var parameters = LivePageLinks.queryParameters(href);
        String cursor = parameters.get("cursor");
        if (cursor == null) throw new IllegalArgumentException("Paper equity continuation link has no cursor");
        String outMode = parameters.get("outMode");
        String measure = parameters.get("measure");
        return Optional.of(getLiveRunPaperEquity(runId, LivePaperEquityQuery.builder()
                .currency(parameters.get("currency"))
                .instrument(parameters.get("instrument"))
                .measure(measure == null ? null : LivePaperEquityCurve.MeasureEnum.fromValue(measure))
                .sinceMs(parseLong(parameters.get("sinceMs")))
                .outMode(outMode == null ? null : EquityCurveOutMode.fromValue(outMode))
                .resample(parseInteger(parameters.get("resample")))
                .differential(parseBoolean(parameters.get("differential")))
                .cursor(cursor)
                .limit(parseInteger(parameters.get("limit")))
                .build()));
    }

    private static String value(LivePaperEquityCurve.MeasureEnum measure) {
        return measure == null ? null : measure.getValue();
    }

    /** Read a strategy's active or most recent live run, including its stream URL while active. */
    public LiveRunWithStream getLive(String strategyId) {
        Objects.requireNonNull(strategyId, "strategyId");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.getLive(strategyId), "getLive"));
    }

    /** Read one caller-owned live run by its canonical run id. */
    public LiveRunDetail getLiveRun(String runId) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.getLiveRun(runId, null), "getLiveRun"));
    }

    /**
     * Read a live run with its cache validator, or confirm an earlier snapshot is current.
     *
     * @param runId canonical live run id
     * @param ifNoneMatch ETag from an earlier read of this run, or null for a full read
     * @return the run and its ETag, or an unchanged result with no run body
     * @throws QTSError when the API rejects the request
     */
    public LiveRunSnapshot getLiveRun(String runId, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> {
            try {
                var response = liveExecutionApi.getLiveRunWithHttpInfo(runId, ifNoneMatch);
                String etag = response.getHeaders().entrySet().stream()
                        .filter(header -> header.getKey().equalsIgnoreCase("ETag"))
                        .flatMap(header -> header.getValue().stream())
                        .findFirst().orElse(null);
                return new LiveRunSnapshot(false, etag, response.getData());
            } catch (ApiException e) {
                if (e.getCode() == 304) {
                    String etag = e.getResponseHeaders() == null ? ifNoneMatch
                            : e.getResponseHeaders().firstValue("ETag").orElse(ifNoneMatch);
                    return new LiveRunSnapshot(true, etag, null);
                }
                throw new QTSError("getLiveRun call failed: " + describe(e), e);
            }
        });
    }

    /** Read the first page of subscription deliveries for the run with the server defaults. */
    public SignalDeliveryPage getLiveRunDeliveries(String runId) {
        return getLiveRunDeliveries(runId, null, null, null);
    }

    /**
     * Read one page of subscription deliveries for the run.
     *
     * @param runId canonical live run id
     * @param status comma-separated delivery statuses, or null for all
     * @param cursor opaque continuation from the previous page, or null
     * @param limit page size, or null for the server default
     * @return the page and its continuation link when present
     * @throws QTSError when the API rejects the request
     */
    public SignalDeliveryPage getLiveRunDeliveries(String runId, String status, String cursor, Integer limit) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.listLiveRunDeliveries(runId, status, cursor, limit), "getLiveRunDeliveries"));
    }

    /** Continue a page of deliveries using its server-provided link. */
    public Optional<SignalDeliveryPage> getNextLiveRunDeliveries(String runId, SignalDeliveryPage page) {
        Objects.requireNonNull(page, "page");
        return LivePageLinks.continuation(page.getLinks())
                .map(query -> getLiveRunDeliveries(runId, query.get("status"), query.get("cursor"), parseInteger(query.get("limit"))));
    }

    /** Read the first page of instruments the run reads or has read with the server defaults. */
    public LiveInstrumentPage getLiveRunInstruments(String runId) {
        return getLiveRunInstruments(runId, null, null);
    }

    /**
     * Read one page of instruments the run reads or has read.
     *
     * @param runId canonical live run id
     * @param cursor opaque continuation from the previous page, or null
     * @param limit page size, or null for the server default
     * @return the page and its continuation link when present
     * @throws QTSError when the API rejects the request
     */
    public LiveInstrumentPage getLiveRunInstruments(String runId, String cursor, Integer limit) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.listLiveRunInstruments(runId, cursor, limit), "getLiveRunInstruments"));
    }

    /** Continue a page of instruments using its server-provided link. */
    public Optional<LiveInstrumentPage> getNextLiveRunInstruments(String runId, LiveInstrumentPage page) {
        Objects.requireNonNull(page, "page");
        return LivePageLinks.continuation(page.getLinks())
                .map(query -> getLiveRunInstruments(runId, query.get("cursor"), parseInteger(query.get("limit"))));
    }

    /** Read the first page of closed paper trades, newest first with the server defaults. */
    public LiveTradePage getLiveRunTrades(String runId) {
        return getLiveRunTrades(runId, null, null, null, null);
    }

    /**
     * Read one page of closed paper trades, newest first.
     *
     * @param runId canonical live run id
     * @param instrument comma-separated instrument symbols, or null
     * @param instrumentId comma-separated instrument ids, or null
     * @param cursor opaque continuation from the previous page, or null
     * @param limit page size, or null for the server default
     * @return the page and its continuation link when present
     * @throws QTSError when the API rejects the request
     */
    public LiveTradePage getLiveRunTrades(String runId, String instrument, String instrumentId, String cursor, Integer limit) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.listLiveRunTrades(runId, instrument, instrumentId, cursor, limit), "getLiveRunTrades"));
    }

    /** Continue a page of trades using its server-provided link. */
    public Optional<LiveTradePage> getNextLiveRunTrades(String runId, LiveTradePage page) {
        Objects.requireNonNull(page, "page");
        return LivePageLinks.continuation(page.getLinks())
                .map(query -> getLiveRunTrades(runId, query.get("instrument"), query.get("instrumentId"), query.get("cursor"), parseInteger(query.get("limit"))));
    }

    /** Replace a run's secret plain-stream URL. Treat the returned URL as a credential. */
    public LiveStreamUrl rotateLiveStream(String runId) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.rotateLiveStream(runId), "rotateLiveStream"));
    }

    /** Revoke a run's plain-stream URL permanently. */
    public LiveStreamRevoked revokeLiveStream(String runId) {
        Objects.requireNonNull(runId, "runId");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.revokeLiveStream(runId), "revokeLiveStream"));
    }

    /** Request that a strategy's live run stop. */
    public LiveRun stopLive(String strategyId) {
        Objects.requireNonNull(strategyId, "strategyId");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.stopLive(strategyId), "stopLive"));
    }

    /** List the authenticated account's live runs, newest first. */
    public LiveListResponse listLive(String cursor, Integer limit) {
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.listLive(cursor, limit), "listLive"));
    }

    /** List public live runs, newest first. */
    public PublicLiveListResponse listPublicLive(String cursor, Integer limit) {
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.listPublicLive(cursor, limit), "listPublicLive"));
    }

    /** Update mutable metadata for a live run. */
    public LiveRunCompact updateLive(String runId, UpdateLiveRequest request) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(request, "request");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.updateLive(runId, request), "updateLive"));
    }

    /** Update live strategy parameters through a typed request. */
    public LiveParamsUpdateResult updateLiveParams(String runId, UpdateLiveParamsRequest request) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(request, "request");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.updateLiveParams(runId, request), "updateLiveParams"));
    }

    /** Connect to one run's real-time signal channel and refresh its token as needed. */
    public CompletableFuture<LiveConnection> connectLive(String runId, LiveConnectionOptions options) {
        return LiveConnection.connect(runId, options, () -> {
            LiveConnectionToken token = withRefreshOn401(() -> callDataset(
                    liveExecutionApi::mintLiveConnectionToken, "mintLiveConnectionToken"));
            if (token == null || token.getToken() == null) {
                throw new QTSError("mintLiveConnectionToken returned an empty token");
            }
            return token.getToken();
        });
    }

    /** Update live strategy parameters using the SDK's fluent request builder. */
    public LiveParamsUpdateResult updateLiveParams(
            String runId, UpdateLiveParamsRequestBuilder request) {
        Objects.requireNonNull(request, "request");
        return updateLiveParams(runId, request.build());
    }

    /** Send a transient command to a running strategy without restarting the run. */
    public LiveCommandResult sendLiveCommand(String runId, SendLiveCommandRequest request) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(request, "request");
        return withRefreshOn401(() -> callDataset(
                () -> liveExecutionApi.sendLiveCommand(runId, request), "sendLiveCommand"));
    }

    /** Send a transient command using the SDK's fluent request builder. */
    public LiveCommandResult sendLiveCommand(String runId, LiveCommandRequestBuilder request) {
        Objects.requireNonNull(request, "request");
        return sendLiveCommand(runId, request.build());
    }

    /** Read one oldest-first page of retained signals. */
    public LiveSignalPage getLiveSignals(
            String runId, Long sinceMs, String instrument, String cursor, Integer limit) {
        return getLiveSignals(runId, new LiveSignalsQuery(sinceMs, instrument, null, cursor, limit));
    }

    /** Read one page of retained signals in the requested order using typed query options. */
    public LiveSignalPage getLiveSignals(String runId, LiveSignalsQuery query) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(query, "query");
        return withRefreshOn401(() -> {
            try {
                return liveExecutionApi.getLiveRunSignals(runId, query.sinceMs(), query.instrument(),
                        query.type(), query.instrumentId(), query.kind(), query.order(),
                        query.cursor(), query.limit());
            } catch (ApiException e) {
                if (e.getCode() == 410) throw new QTSLiveSignalCursorExpiredError(e);
                throw new QTSError("getLiveSignals call failed: " + describe(e), e);
            }
        });
    }

    /** Read the next page using its server-provided continuation link. */
    public Optional<LiveSignalPage> getNextLiveSignals(String runId, LiveSignalPage page) {
        Objects.requireNonNull(page, "page");
        return LivePageLinks.continuation(page.getLinks()).map(parameters -> getLiveSignals(runId,
                new LiveSignalsQuery(parseLong(parameters.get("sinceMs")), parameters.get("instrument"),
                        parameters.get("type"), parameters.get("cursor"), parseInteger(parameters.get("limit")),
                        parameters.get("instrumentId"), parameters.get("kind"), parameters.get("order"))));
    }

    private static Long parseLong(String value) { return value == null ? null : Long.valueOf(value); }
    private static Integer parseInteger(String value) { return value == null ? null : Integer.valueOf(value); }
    private static Boolean parseBoolean(String value) { return value == null ? null : Boolean.valueOf(value); }

    /**
     * Stream a local file to the initial presigned target without attaching API credentials.
     *
     * @param created result returned by {@link #createDataset(CreateDatasetRequest)}
     * @param file readable regular file to upload
     * @throws com.qtsurfer.api.sdk.errors.QTSUploadError when the transfer fails
     */
    public void uploadDatasetFile(DatasetCreated created, Path file) {
        DatasetUploads.upload(uploadHttpClient(), created, file);
    }

    /**
     * Stream a local file to a reopened presigned target without attaching API credentials.
     *
     * @param session session returned by {@link #openDatasetUpload(String)}
     * @param file readable regular file to upload
     * @throws com.qtsurfer.api.sdk.errors.QTSUploadError when the transfer fails
     */
    public void uploadDatasetFile(DatasetUploadSession session, Path file) {
        DatasetUploads.upload(uploadHttpClient(), session, file);
    }

    /**
     * List available exchanges on the platform. Synchronous — blocks the
     * calling thread for the HTTP round trip. Participates in the
     * session's refresh-on-401 policy: an unauthorized response triggers
     * one token refresh and one retry of this call.
     *
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public List<Exchange> getExchanges() {
        return withRefreshOn401(() -> {
            try {
                return exchangeApi.listExchanges();
            } catch (ApiException e) {
                throw new QTSError("exchanges call failed: " + describe(e), e);
            }
        });
    }

    /** @deprecated Use {@link #getExchanges()}. */
    @Deprecated(forRemoval = false)
    public List<Exchange> exchanges() { return getExchanges(); }

    /**
     * List instruments available on the given exchange, including
     * per-data-type coverage and market info. Synchronous — blocks the
     * calling thread for the HTTP round trip. Participates in the
     * session's refresh-on-401 policy: an unauthorized response triggers
     * one token refresh and one retry of this call.
     *
     * @param exchangeId exchange identifier (e.g. {@code "binance"})
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public List<InstrumentDetail> getInstruments(String exchangeId) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        return withRefreshOn401(() -> {
            try {
                return MarketCatalogues.instruments(exchangeApi.listInstruments(exchangeId));
            } catch (ApiException e) {
                throw new QTSError("instruments call failed: " + describe(e), e);
            }
        });
    }

    /** @deprecated Use {@link #getInstruments(String)}. */
    @Deprecated(forRemoval = false)
    public List<InstrumentDetail> instruments(String exchangeId) { return getInstruments(exchangeId); }

    /**
     * List the instruments of one market segment of the given exchange,
     * including per-data-type coverage and market info. Synchronous — blocks
     * the calling thread for the HTTP round trip. Participates in the
     * session's refresh-on-401 policy: an unauthorized response triggers one
     * token refresh and one retry of this call.
     *
     * <p>Unwraps the same {@code InstrumentListResponse} HAL envelope as
     * {@link #instruments(String)} and returns just the instrument list. The
     * single-argument overload is the default-segment shortcut and lists the
     * {@code spot} segment.
     *
     * @param exchangeId exchange identifier (e.g. {@code "binance"})
     * @param segment    market segment to list: {@code "spot"} or
     *                   {@code "futures"}
     * @return the instruments of that segment
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public List<InstrumentDetail> getInstruments(String exchangeId, String segment) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        Objects.requireNonNull(segment, "segment");
        return withRefreshOn401(() -> {
            try {
                return MarketCatalogues.instruments(exchangeApi.listSegmentInstruments(exchangeId, segment));
            } catch (ApiException e) {
                throw new QTSError("instruments call failed: " + describe(e), e);
            }
        });
    }

    /** @deprecated Use {@link #getInstruments(String, String)}. */
    @Deprecated(forRemoval = false)
    public List<InstrumentDetail> instruments(String exchangeId, String segment) {
        return getInstruments(exchangeId, segment);
    }

    /**
     * Read ranked pools for a DEX venue's default protocol, with refresh-on-401.
     *
     * @param exchangeId DEX exchange id from {@link #getExchanges()}
     * @return pools; use the id, not the symbol, as a live instrument
     * @throws QTSError on HTTP failure or a CEX catalogue
     */
    public List<PoolDetail> getPools(String exchangeId) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        return withRefreshOn401(() -> {
            try {
                return MarketCatalogues.pools(exchangeApi.listInstruments(exchangeId));
            } catch (ApiException e) {
                throw new QTSError("pools call failed: " + describe(e), e);
            }
        });
    }

    /**
     * Read ranked pools for one DEX protocol, with refresh-on-401.
     *
     * @param exchangeId DEX exchange id from {@link #getExchanges()}
     * @param segment protocol listed for the exchange
     * @return typed pools with tokens, fees, liquidity and optional price/volume
     * @throws QTSError on HTTP failure or a CEX catalogue
     */
    public List<PoolDetail> getPools(String exchangeId, String segment) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        Objects.requireNonNull(segment, "segment");
        return withRefreshOn401(() -> {
            try {
                return MarketCatalogues.pools(exchangeApi.listSegmentInstruments(exchangeId, segment));
            } catch (ApiException e) {
                throw new QTSError("pools call failed: " + describe(e), e);
            }
        });
    }

    /**
     * Download tickers with timestamp-unit and provisional headers; retries one refreshed 401.
     *
     * @param exchangeId centralized exchange id
     * @param base base asset
     * @param quote quote asset
     * @param hour UTC hour within the download window, {@code YYYY-MM-DDTHH}
     * @param format binary format; null defaults to Lastra
     * @return response whose body the caller must close
     * @throws QTSDownloadError on HTTP or transport failure
     */
    public BinaryDownload downloadTickersWithMetadata(
            String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        return withRefreshOn401(() -> {
            try {
                return downloads.getTickersHourWithMetadata(exchangeId, base, quote, hour,
                        (format == null ? DownloadFormat.LASTRA : format).wire());
            } catch (ApiException e) {
                throw new QTSDownloadError("tickers download failed: " + describe(e), e);
            }
        });
    }

    /**
     * Download klines with response metadata; retries one refreshed 401.
     *
     * @see #downloadTickersWithMetadata(String, String, String, String, DownloadFormat)
     */
    public BinaryDownload downloadKlinesWithMetadata(
            String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        return withRefreshOn401(() -> {
            try {
                return downloads.getKlinesHourWithMetadata(exchangeId, base, quote, hour,
                        (format == null ? DownloadFormat.LASTRA : format).wire());
            } catch (ApiException e) {
                throw new QTSDownloadError("klines download failed: " + describe(e), e);
            }
        });
    }

    /** Equivalent to {@link #tickers(String, String, String, String, DownloadFormat)} with {@link DownloadFormat#LASTRA}. */
    public InputStream downloadTickers(String exchangeId, String base, String quote, String hour) {
        return downloadTickers(exchangeId, base, quote, hour, DownloadFormat.LASTRA);
    }

    /**
     * Download one hour of raw tickers for an instrument as a streaming
     * {@link InputStream}. Synchronous; the caller is responsible for
     * closing the returned stream. Participates in the session's
     * refresh-on-401 policy: an unauthorized response triggers one token
     * refresh and one retry of this call.
     *
     * @throws QTSDownloadError on HTTP 4xx/5xx or transport failure
     */
    public InputStream downloadTickers(String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        Objects.requireNonNull(format, "format");
        return withRefreshOn401(() -> {
            try {
                return downloads.getTickersHour(exchangeId, base, quote, hour, format.wire());
            } catch (ApiException e) {
                throw new QTSDownloadError("tickers download failed: " + describe(e), e);
            }
        });
    }

    /** @deprecated Use {@link #downloadTickers(String, String, String, String)}. */
    @Deprecated(forRemoval = false)
    public InputStream tickers(String exchangeId, String base, String quote, String hour) {
        return downloadTickers(exchangeId, base, quote, hour);
    }

    /** @deprecated Use {@link #downloadTickers(String, String, String, String, DownloadFormat)}. */
    @Deprecated(forRemoval = false)
    public InputStream tickers(String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        return downloadTickers(exchangeId, base, quote, hour, format);
    }

    /** Equivalent to {@link #klines(String, String, String, String, DownloadFormat)} with {@link DownloadFormat#LASTRA}. */
    public InputStream downloadKlines(String exchangeId, String base, String quote, String hour) {
        return downloadKlines(exchangeId, base, quote, hour, DownloadFormat.LASTRA);
    }

    /**
     * Download one hour of klines for an instrument as a streaming
     * {@link InputStream}. See
     * {@link #tickers(String, String, String, String, DownloadFormat)} for
     * blocking, closing, and refresh semantics.
     *
     * @throws QTSDownloadError on HTTP 4xx/5xx or transport failure
     */
    public InputStream downloadKlines(String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        Objects.requireNonNull(format, "format");
        return withRefreshOn401(() -> {
            try {
                return downloads.getKlinesHour(exchangeId, base, quote, hour, format.wire());
            } catch (ApiException e) {
                throw new QTSDownloadError("klines download failed: " + describe(e), e);
            }
        });
    }

    /** @deprecated Use {@link #downloadKlines(String, String, String, String)}. */
    @Deprecated(forRemoval = false)
    public InputStream klines(String exchangeId, String base, String quote, String hour) {
        return downloadKlines(exchangeId, base, quote, hour);
    }

    /** @deprecated Use {@link #downloadKlines(String, String, String, String, DownloadFormat)}. */
    @Deprecated(forRemoval = false)
    public InputStream klines(String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        return downloadKlines(exchangeId, base, quote, hour, format);
    }

    private HttpClient uploadHttpClient() {
        HttpClient client = options.httpClient() != null ? options.httpClient() : HttpClient.newHttpClient();
        return QTSurferFailoverHttpClient.wrap(client);
    }

    // ---- Refresh-on-401 plumbing ----

    private <T> T withRefreshOn401(Supplier<T> call) {
        ensureToken();
        try {
            return call.get();
        } catch (QTSError e) {
            if (!isUnauthorized(e)) throw e;
            cached.set(null);
            mirror();
            refresh();
            return call.get();
        }
    }

    private <T> CompletableFuture<T> withRefreshOn401Async(Supplier<CompletableFuture<T>> call) {
        ensureToken();
        return call.get().handle((value, ex) -> {
            if (ex == null) return CompletableFuture.completedFuture(value);
            Throwable cause = unwrap(ex);
            if (!(cause instanceof QTSError qts) || !isUnauthorized(qts)) {
                CompletableFuture<T> fail = new CompletableFuture<>();
                fail.completeExceptionally(ex);
                return fail;
            }
            cached.set(null);
            mirror();
            refresh();
            return call.get();
        }).thenCompose(f -> f);
    }

    private static <T> T callDataset(ApiCalls.ApiCall<T> call, String operation) {
        return ApiCalls.call(call, operation + " call failed", QTSError::new);
    }

    private static boolean isUnauthorized(QTSError e) {
        Throwable c = e.getCause();
        return c instanceof ApiException api && api.getCode() == 401;
    }

    private static Throwable unwrap(Throwable t) {
        if (t instanceof CompletionException ce && ce.getCause() != null) {
            return ce.getCause();
        }
        return t;
    }

    private static String describe(ApiException e) {
        if (e.getResponseBody() != null && !e.getResponseBody().isBlank()) {
            return "HTTP " + e.getCode() + " — " + e.getResponseBody();
        }
        return "HTTP " + e.getCode();
    }

    // ---- Factory ----

    /**
     * Mint a fresh session from the given API key.
     *
     * <p>If {@code apikey} is {@code null} or blank, the value is read from
     * the {@code QTSURFER_APIKEY} environment variable. A {@link QTSAuthError}
     * is raised when neither source yields a usable API key, or when the
     * initial JWT exchange fails.
     */
    public static AuthenticatedClient authenticate(String apikey, AuthOptions opts) {
        String resolved = resolveApikey(apikey);
        AuthOptions o = opts != null ? opts : AuthOptions.defaults();

        // ApiClient for the mint call — interceptor pins X-API-Key.
        ApiClient mintClient = buildApiClient(o, b -> b.header("X-API-Key", resolved));
        AuthApi mintApi = new AuthApi(mintClient);
        return open(o, apiKeyMinter(mintApi));
    }

    /**
     * Wire the workflow surface around {@code minter} and perform the initial
     * mint. Shared by every factory; the only thing that differs between them
     * is how a token is obtained.
     */
    private static AuthenticatedClient open(AuthOptions o, TokenMinter minter) {
        // Container ref shared between the request interceptor and the
        // session itself, so refresh() swapping the cached token is visible
        // to subsequent api-client calls without rebuilding the client.
        AtomicReference<AuthTokenResponse> shared = new AtomicReference<>();
        ApiClient apiClient = buildApiClient(o, b -> {
            AuthTokenResponse t = shared.get();
            if (t != null && t.getAccessToken() != null) {
                b.header("Authorization", "Bearer " + t.getAccessToken());
            }
        });

        BacktestingApi backtestingApi = new BacktestingApi(apiClient);
        ExecutorService exec = o.executor() != null ? o.executor() : ForkJoinPool.commonPool();
        HttpStrategyCompileClient compileClient = new HttpStrategyCompileClient(apiClient);
        BacktestWorkflow workflow = new BacktestWorkflow(compileClient, backtestingApi, exec);
        SweepWorkflow sweeps = new SweepWorkflow(compileClient, backtestingApi, exec);
        ExchangeBinaryDownloads downloads = new ExchangeBinaryDownloads(apiClient);
        ExchangeApi exchangeApi = new ExchangeApi(apiClient);
        StrategyApi strategyApi = new StrategyApi(apiClient);
        DatasetApi datasetApi = new DatasetApi(apiClient);
        AccountApi accountApi = new AccountApi(apiClient);
        LiveExecutionApi liveExecutionApi = new LiveExecutionApi(apiClient);

        AuthenticatedClient session = new AuthenticatedClient(
                o, minter, workflow, sweeps, downloads, exchangeApi, strategyApi, datasetApi,
                accountApi, liveExecutionApi);
        // Keep `shared` mirrored to the session's cache via a bridge thread-safely.
        session.linkBearerRef(shared);

        // Initial mint so the session is usable immediately.
        session.ensureToken();
        return session;
    }

    /** Equivalent to {@link #authenticate(String, AuthOptions)} with {@link AuthOptions#defaults()}. */
    public static AuthenticatedClient authenticate(String apikey) {
        return authenticate(apikey, AuthOptions.defaults());
    }

    /**
     * Equivalent to {@link #authenticate(String, AuthOptions)} with a
     * {@code null} apikey (resolved from {@code QTSURFER_APIKEY}) and
     * {@link AuthOptions#defaults()}.
     */
    public static AuthenticatedClient authenticate() {
        return authenticate(null, AuthOptions.defaults());
    }

    /**
     * Open a session whose tokens come from {@code source} instead of an API
     * key.
     *
     * <p>Everything else is the same as for {@link #authenticate(String, AuthOptions)}:
     * the token is fetched once here, so the session is usable on return;
     * it is fetched again shortly before the previous token's {@code expires_in}
     * elapses and after a {@code 401}, with the original call retried once; the
     * token is mirrored to {@code opts.store()}; and every workflow method
     * behaves identically. No API key is read or sent and the token endpoint is
     * never called.
     *
     * <p>If {@code opts.store()} already holds a token, the session starts from
     * that one and does not call the source until it needs a new token, exactly
     * as an API-key session does. The default in-memory store starts empty.
     *
     * <p>The source is called from {@link #refresh()}, which is synchronized,
     * but possibly from different threads over the session's life; see
     * {@link TokenSource} for what that asks of an implementation.
     *
     * @param source where fresh tokens come from; must not be {@code null}
     * @param opts   session configuration; {@code null} means {@link AuthOptions#defaults()}
     * @return a session holding a token from {@code source}
     * @throws NullPointerException if {@code source} is {@code null}
     * @throws QTSAuthError if the initial fetch fails, returns nothing, or
     *         returns a token without an {@code access_token}; the source's own
     *         exception, if any, is the cause
     */
    public static AuthenticatedClient withTokenSource(TokenSource source, AuthOptions opts) {
        Objects.requireNonNull(source, "source");
        AuthOptions o = opts != null ? opts : AuthOptions.defaults();
        return open(o, tokenSourceMinter(source));
    }

    /** Equivalent to {@link #withTokenSource(TokenSource, AuthOptions)} with {@link AuthOptions#defaults()}. */
    public static AuthenticatedClient withTokenSource(TokenSource source) {
        return withTokenSource(source, AuthOptions.defaults());
    }

    /** How this session obtains a fresh token. Throws {@link QTSAuthError} on any failure. */
    @FunctionalInterface
    interface TokenMinter {
        AuthTokenResponse mint();
    }

    /** The API-key exchange: {@code POST /v1/auth/token} with the key pinned by the mint client. */
    private static TokenMinter apiKeyMinter(AuthApi mintApi) {
        return () -> {
            AuthTokenResponse fresh;
            try {
                fresh = mintApi.authenticate();
            } catch (ApiException e) {
                throw new QTSAuthError("authenticate() failed: HTTP " + e.getCode(), e);
            }
            if (fresh == null) {
                throw new QTSAuthError("authenticate() returned an empty response");
            }
            return fresh;
        };
    }

    /** A caller-supplied {@link TokenSource}; every failure surfaces as {@link QTSAuthError}. */
    private static TokenMinter tokenSourceMinter(TokenSource source) {
        return () -> {
            AuthTokenResponse fresh;
            try {
                fresh = source.fetch();
            } catch (QTSAuthError e) {
                throw e;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new QTSAuthError("token source interrupted", e);
            } catch (Exception e) {
                throw new QTSAuthError("token source failed: " + e.getClass().getSimpleName(), e);
            }
            if (fresh == null) {
                throw new QTSAuthError("token source returned an empty response");
            }
            String accessToken = fresh.getAccessToken();
            if (accessToken == null || accessToken.isBlank()) {
                throw new QTSAuthError("token source returned a token without an access_token");
            }
            return fresh;
        };
    }

    /**
     * Wire the bearer-token interceptor's reference to this session's cache.
     * Called by the factory.
     */
    private void linkBearerRef(AtomicReference<AuthTokenResponse> bearerRef) {
        this.bearerRef = bearerRef;
        AuthTokenResponse current = cached.get();
        if (current != null) bearerRef.set(current);
    }

    private volatile AtomicReference<AuthTokenResponse> bearerRef;

    private void mirror() {
        AtomicReference<AuthTokenResponse> r = bearerRef;
        if (r != null) r.set(cached.get());
    }

    private static ApiClient buildApiClient(AuthOptions opts, Consumer<HttpRequest.Builder> headers) {
        ApiClient c = ApiClients.create();
        c.updateBaseUri(opts.baseUrl().toString());
        c.setRequestInterceptor(headers);
        return c;
    }

    private static String resolveApikey(String explicit) {
        return resolveApikey(explicit, System.getenv(APIKEY_ENV_VAR));
    }

    /** Package-private overload exposed for unit tests. */
    static String resolveApikey(String explicit, String envValue) {
        if (explicit != null && !explicit.isBlank()) return explicit;
        if (envValue != null && !envValue.isBlank()) return envValue;
        throw new QTSAuthError(
                "authenticate() requires an apikey (argument or " + APIKEY_ENV_VAR + " env var)");
    }
}
