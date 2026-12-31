package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.BacktestList;
import com.qtsurfer.api.client.model.SweepGroupValidation;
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
import com.qtsurfer.api.sdk.internal.PaperReads;
import com.qtsurfer.api.client.api.BacktestingApi;
import com.qtsurfer.api.client.api.AccountApi;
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
import com.qtsurfer.api.client.model.Collection;
import com.qtsurfer.api.client.model.CollectionCreateRequest;
import com.qtsurfer.api.client.model.CollectionDeleted;
import com.qtsurfer.api.client.model.CollectionUpdateRequest;
import com.qtsurfer.api.client.model.CreateDatasetRequest;
import com.qtsurfer.api.client.model.DatasetMoveRequest;
import com.qtsurfer.api.client.model.Account;
import com.qtsurfer.api.client.model.PlanList;
import com.qtsurfer.api.client.model.SweepValidation;
import com.qtsurfer.api.client.model.AccountUsage;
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
import com.qtsurfer.api.client.model.LiveListResponse;
import com.qtsurfer.api.client.model.LivePaper;
import com.qtsurfer.api.client.model.LivePaperEquityCurve;
import com.qtsurfer.api.client.model.PublicLiveListResponse;
import com.qtsurfer.api.client.model.StartLiveRequest;
import com.qtsurfer.api.client.model.SendLiveCommandRequest;
import com.qtsurfer.api.client.model.UpdateLiveParamsRequest;
import com.qtsurfer.api.client.model.UpdateLiveRequest;
import com.qtsurfer.api.client.model.StrategySummary;
import com.qtsurfer.api.client.model.ResultMap;
import com.qtsurfer.api.client.model.StrategyState;
import com.qtsurfer.api.sdk.auth.AuthOptions;
import com.qtsurfer.api.sdk.auth.AuthenticatedClient;
import com.qtsurfer.api.sdk.auth.TokenSource;
import com.qtsurfer.api.sdk.errors.QTSDownloadError;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSLiveSignalCursorExpiredError;
import com.qtsurfer.api.sdk.internal.ApiClients;
import com.qtsurfer.api.sdk.internal.DatasetUploads;
import com.qtsurfer.api.sdk.internal.HttpStrategyCompileClient;
import com.qtsurfer.api.sdk.internal.LivePageLinks;
import com.qtsurfer.api.sdk.internal.ValidationOutcomes;
import com.qtsurfer.api.sdk.workflows.BacktestWorkflow;
import com.qtsurfer.api.sdk.workflows.SweepWorkflow;

import com.qtsurfer.api.sdk.internal.Plans;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ForkJoinPool;

/**
 * High-level SDK for the QTSurfer platform.
 *
 * <h2>Quick start</h2>
 * <pre>{@code
 * QTSurfer qts = QTSurfer.builder()
 *     .baseUrl("https://api.qtsurfer.net/v1")
 *     .token(System.getenv("JWT_API_TOKEN"))
 *     .build();
 *
 * // One-shot shortcut:
 * ResultMap result = qts.backtest(request, options).join();
 *
 * // Or decomposed for streaming / reuse:
 * Strategy strategy = qts.compile(source).join();
 * Backtest job = strategy.backtest(request, options).join();
 * job.progress().subscribe( ... );
 * ResultMap result = job.await().join();
 *
 * // Or sweep a parameter grid instead of running one configuration:
 * Sweep sweep = qts.sweep(sweepRequest).join();
 * ExecuteSweepResult leaderboard = sweep.await().join();
 * }</pre>
 */
public final class QTSurfer {

    private final QTSurferOptions options;
    private final BacktestWorkflow backtestWorkflow;
    private final SweepWorkflow sweepWorkflow;
    private final ExchangeBinaryDownloads downloads;
    private final ExchangeApi exchangeApi;
    private final StrategyApi strategyApi;
    private final DatasetApi datasetApi;
    private final AccountApi accountApi;
    private final LiveExecutionApi liveExecutionApi;

    private QTSurfer(QTSurferOptions options, BacktestWorkflow backtestWorkflow,
                     SweepWorkflow sweepWorkflow, ExchangeBinaryDownloads downloads,
                     ExchangeApi exchangeApi, StrategyApi strategyApi, DatasetApi datasetApi,
                     AccountApi accountApi, LiveExecutionApi liveExecutionApi) {
        this.options = options;
        this.backtestWorkflow = backtestWorkflow;
        this.sweepWorkflow = sweepWorkflow;
        this.downloads = downloads;
        this.exchangeApi = exchangeApi;
        this.strategyApi = strategyApi;
        this.datasetApi = datasetApi;
        this.accountApi = accountApi;
        this.liveExecutionApi = liveExecutionApi;
    }

    /** Configuration this client was built with. */
    public QTSurferOptions options() { return options; }

    /** Compile a strategy source. Resolves with a {@link Strategy} handle you can reuse. */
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
     * submitted code and will not succeed by retrying alone.
     *
     * @param options tuning knobs; only {@code onProgress} is used here (a
     *                single {@code COMPILING} event) — polling and timeout
     *                settings do not apply to this stage
     */
    public CompletableFuture<Strategy> compile(String source, BacktestOptions options) {
        Objects.requireNonNull(source, "source");
        return backtestWorkflow.compile(source, options);
    }

    /** Convenience: compile the strategy embedded in the given request. */
    public CompletableFuture<Strategy> compile(BacktestRequest request) {
        Objects.requireNonNull(request, "request");
        return compile(request.strategy(), BacktestOptions.defaults());
    }

    /**
     * Convenience overload that compiles {@link BacktestRequest#strategy()}
     * with the given options, ignoring every other field of the request.
     * See {@link #compile(String, BacktestOptions)}.
     */
    public CompletableFuture<Strategy> compile(BacktestRequest request, BacktestOptions options) {
        Objects.requireNonNull(request, "request");
        return compile(request.strategy(), options);
    }

    /**
     * Ask the platform to check that a registered strategy can actually run.
     * The compiled class is instantiated and driven through a bounded
     * synthetic series, so a wiring fault surfaces here instead of at the
     * first backtest. Synchronous — blocks the calling thread for the HTTP
     * round trip.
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
        try {
            return ValidationOutcomes.of(
                    strategyId, strategyApi.validateStrategyWithHttpInfo(strategyId));
        } catch (ApiException e) {
            throw new QTSError("validateStrategy call failed: " + describe(e), e);
        }
    }

    /**
     * Fetch what the platform knows about a registered strategy: that it
     * compiled, what market data the compiled class needs, and what
     * validating it found. Synchronous — blocks the calling thread for the
     * HTTP round trip.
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
        try {
            return strategyApi.getStrategy(strategyId);
        } catch (ApiException e) {
            throw new QTSError("strategyState call failed: " + describe(e), e);
        }
    }

    /** @deprecated Use {@link #getStrategyState(String)}. */
    @Deprecated(forRemoval = false)
    public StrategyState strategyState(String strategyId) { return getStrategyState(strategyId); }

    /**
     * List every strategy registered under this account and not since
     * deleted, most recently compiled first. Synchronous — blocks the
     * calling thread for the HTTP round trip.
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
        try {
            return strategyApi.listStrategies(includeDeleted).getStrategies();
        } catch (ApiException e) {
            throw new QTSError("listStrategies call failed: " + describe(e), e);
        }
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
        try {
            strategyApi.deleteStrategy(strategyId);
        } catch (ApiException e) {
            throw new QTSError("deleteStrategy call failed: " + describe(e), e);
        }
    }

    /**
     * Fetch the exact source last submitted for a registered strategy id —
     * the same text {@link #compile(String)} derived {@code strategyId}
     * from, whitespace and comments included. Synchronous — blocks the
     * calling thread for the HTTP round trip.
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
        try {
            return strategyApi.getStrategyCode(strategyId).getCode();
        } catch (ApiException e) {
            throw new QTSError("getStrategyCode call failed: " + describe(e), e);
        }
    }

    /**
     * Run the full compile → prepare → execute → await pipeline as a single future.
     * Equivalent to
     * {@code compile(request).thenCompose(s -> s.backtest(request, options)).thenCompose(Backtest::await)}.
     */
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
     * @param options tuning knobs (poll interval, timeout, progress
     *                callback) applied to every stage of the pipeline
     */
    public CompletableFuture<ResultMap> executeBacktest(BacktestRequest request, BacktestOptions options) {
        Objects.requireNonNull(request, "request");
        return backtestWorkflow.runFull(request, options);
    }

    /** @deprecated Use {@link #executeBacktest(BacktestRequest)}. */
    @Deprecated(forRemoval = false)
    public CompletableFuture<ResultMap> backtest(BacktestRequest request) { return executeBacktest(request); }

    /** @deprecated Use {@link #executeBacktest(BacktestRequest, BacktestOptions)}. */
    @Deprecated(forRemoval = false)
    public CompletableFuture<ResultMap> backtest(BacktestRequest request, BacktestOptions options) {
        return executeBacktest(request, options);
    }

    /**
     * Read what the platform holds for a backtest run, addressed by the
     * exchange it ran on and the id of its execute job. Synchronous — blocks
     * the calling thread for the HTTP round trip.
     *
     * <p><strong>The run does not have to be one this process started.</strong>
     * Every other route to a run's numbers in this SDK goes through the handle
     * {@link #backtest(BacktestRequest)} or
     * {@link Strategy#backtest(BacktestRequest)} hands back, and that handle
     * only exists in the process that submitted the run.
     * A job id that arrived from anywhere else — another client, another
     * session, this one before a restart — has no handle behind it, and this
     * is how to ask the platform about it directly. It compiles nothing,
     * prepares nothing, submits nothing, and starts no second run.
     *
     * <p><strong>A run that ended badly is an answer, not a failure of this
     * call.</strong> The {@link BacktestOutcome} handed back says which of
     * four things the platform is reporting — the run finished, it failed, it
     * was cancelled, or it is still going and has nothing final to say yet.
     * Only a job the platform does not recognise for this caller raises, as a
     * {@code 404}. That is a deliberate departure from
     * {@link Backtest#await()}, which completes exceptionally on a failed or
     * aborted run: a caller waiting for a result it asked for is not getting
     * one, whereas a caller asking what happened to a job is.
     *
     * <p>Waiting for a run to finish remains {@link Backtest#await()}'s job,
     * on the process that started it. This does not poll — it is a snapshot,
     * and {@link BacktestOutcome.InProgress} means ask again later.
     *
     * <p><strong>{@code exchangeId} is required and cannot be guessed.</strong>
     * A run's result is addressed under the exchange it was submitted against,
     * so a job id on its own does not identify the resource and there is
     * nothing sensible to default the exchange to. An id carried to the wrong
     * exchange does not name the same run.
     *
     * @param exchangeId exchange the run was submitted against (e.g. {@code "binance"})
     * @param jobId      id of the execute job, as carried by
     *                   {@link Backtest#id()} on the process that submitted it
     * @throws QTSError on HTTP 4xx/5xx (including the {@code 404} above) or
     *                  transport failure
     */
    public BacktestOutcome getBacktestResult(String exchangeId, String jobId) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        Objects.requireNonNull(jobId, "jobId");
        return backtestWorkflow.readResult(exchangeId, jobId);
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
        return backtestWorkflow.readResult(exchangeId, type, jobId);
    }

    /** @deprecated Use {@link #getBacktestResult(String, String)}. */
    @Deprecated(forRemoval = false)
    public BacktestOutcome backtestResult(String exchangeId, String jobId) {
        return getBacktestResult(exchangeId, jobId);
    }

    /**
     * Equivalent to {@link #sweep(SweepRequest, SweepOptions)} with
     * {@link SweepOptions#defaults()}.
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
        return sweepWorkflow.validate(request, options);
    }

    /** Read retained backtest, sweep and sweep-group history. */
    public BacktestList getBacktests(BacktestHistoryQuery query) {
        return sweepWorkflow.getBacktests(query);
    }

    /** Check the prospective work and offsets of a group without submitting it. */
    public CompletableFuture<SweepGroupValidation> validateSweepGroup(SweepGroupRequest request) {
        return sweepWorkflow.validateGroup(request);
    }

    /**
     * Run the full compile → prepare → executeSweep pipeline and resolve once
     * the platform has accepted the sweep, handing back a {@link Sweep} that
     * keeps polling the leaderboard in the background.
     *
     * <p>The whole sweep is one call because the execute-sweep endpoint is
     * addressed by the id of an already-prepared dataset: exposing the stages
     * separately would hand dataset lifecycle to the caller and buy nothing.
     * Preparing is idempotent, so sweeping the same window twice prepares it
     * once.
     *
     * <p>The returned future completes exceptionally with
     * {@link com.qtsurfer.api.sdk.errors.QTSStrategyCompileError} if
     * compilation fails,
     * {@link com.qtsurfer.api.sdk.errors.QTSPreparationError} if data
     * preparation fails,
     * {@link com.qtsurfer.api.sdk.errors.QTSExecutionError} if the platform
     * rejects the sweep — an expanded grid over the server limit, or a
     * walk-forward request whose fold count multiplies past the sweep budget,
     * both answer {@code 400} — or
     * {@link com.qtsurfer.api.sdk.errors.QTSTimeoutError} if a stage exceeds
     * its configured timeout.
     *
     * <p>What the sweep <em>found</em> arrives through {@link Sweep#await()},
     * which is also where the semantics of the leaderboard are documented.
     * Acceptance already answers three things worth reading before any result
     * exists — the effective seed, whether this submission enqueued anything,
     * and whether this is a walk-forward sweep — see {@link Sweep#accepted()}.
     *
     * @param request the grid, the instrument, and the window
     * @param options tuning knobs (poll interval, timeout, progress callback,
     *                leaderboard ordering) applied to every stage of the pipeline
     * @return the handle, once the platform has accepted the sweep
     */
    public CompletableFuture<Sweep> sweep(SweepRequest request, SweepOptions options) {
        Objects.requireNonNull(request, "request");
        return sweepWorkflow.submit(request, options);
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
     * Run one parameter sweep over several of your own datasets, then resolve once the platform has
     * accepted the group, handing back a {@link SweepGroup} that keeps polling the leaderboard in
     * the background.
     *
     * <p>Each dataset gets an ordinary sweep with the same grid and seed, and the leaderboard scores
     * every parameter vector across the datasets: in how many it traded, in how many it gained, and
     * how those gains and losses add up. Name the datasets by collection (less any exclusions) or by
     * list, see {@link SweepGroupRequest}.
     *
     * <p>The workflow is compile, then submit. There is no prepare stage and no {@code requestId}:
     * the platform prepares each dataset itself, over the whole span of its current version, when it
     * accepts the submit. The submit freezes the selection, so a dataset added to a collection
     * later is not in a group already submitted, and answers with the frozen list on
     * {@link SweepGroup#getAccepted()}.
     *
     * <p>The returned future completes exceptionally with
     * {@link com.qtsurfer.api.sdk.errors.QTSStrategyCompileError} if compilation fails,
     * {@link com.qtsurfer.api.sdk.errors.QTSExecutionError} if the platform rejects the group, or
     * {@link com.qtsurfer.api.sdk.errors.QTSTimeoutError} if a stage exceeds its configured
     * timeout. A rejection is {@code 400} and names <em>every</em> dataset that is refused and why
     * (deleted, without a ready version, holding the wrong kind of data for the request's
     * {@code type}, or spanning more than the plan allows), fewer than two datasets, or a grid
     * over a limit; nothing is created when any dataset is refused. A collection that does not exist
     * or is not yours is {@code 404}, a strategy that cannot run is {@code 402} or {@code 409}, and
     * sweep capacity or the concurrency limit is {@code 429}.
     *
     * <p>What the group <em>found</em> arrives through {@link SweepGroup#await()}, which is also
     * where the semantics of the leaderboard are documented. A group counts as one of your running
     * executions until a read shows it has ended or it is cancelled, so read it through to the end
     * with {@link SweepGroup#await()} or stop it with {@link SweepGroup#cancel()}.
     *
     * @param request the datasets and the grid
     * @param options tuning knobs (poll interval, timeout, progress callback, leaderboard order)
     *                applied to the execute stage; {@code null} takes
     *                {@link SweepGroupOptions#defaults()}
     * @return the handle, once the platform has accepted the group
     */
    public CompletableFuture<SweepGroup> executeSweepGroup(SweepGroupRequest request, SweepGroupOptions options) {
        Objects.requireNonNull(request, "request");
        return sweepWorkflow.submitGroup(request, options);
    }

    /**
     * Read a retained sweep trial's equity curve without starting or polling a sweep.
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
        return backtestWorkflow.getSweepRunEquityCurve(
                exchangeId, requestId, sweepId, runIx, outMode, resample, differential);
    }

    /** {@link #getSweepRunEquityCurve(String, String, String, int, EquityCurveOutMode, Integer, Boolean)} for a sweep of the given data type. */
    public EquityCurveResult getSweepRunEquityCurve(
            String exchangeId, DataSourceType type, String requestId, String sweepId, int runIx,
            EquityCurveOutMode outMode, Integer resample, Boolean differential) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(sweepId, "sweepId");
        return backtestWorkflow.getSweepRunEquityCurve(
                exchangeId, type, requestId, sweepId, runIx, outMode, resample, differential);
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
        return BoundedEquityCurve.decode(getSweepRunEquityCurve(
                exchangeId, requestId, sweepId, runIx, EquityCurveOutMode.SHORT, limit, true), limit);
    }

    /** Create a dataset and its first presigned upload session. */
    public DatasetCreated createDataset(CreateDatasetRequest request) {
        Objects.requireNonNull(request, "request");
        try {
            return datasetApi.createDataset(request);
        } catch (ApiException e) {
            throw new QTSError("createDataset call failed: " + describe(e), e);
        }
    }

    /** Start an external-history import into a new dataset. */
    public DatasetImportCreated importDataset(DatasetImportRequest request) {
        Objects.requireNonNull(request, "request");
        try {
            return datasetApi.importDataset(request);
        } catch (ApiException e) {
            throw new QTSError("importDataset call failed: " + describe(e), e);
        }
    }

    /** Read the fetch and ingest state for one external-history import. */
    public DatasetImportState getDatasetImport(String datasetId, String importId) {
        Objects.requireNonNull(datasetId, "datasetId");
        Objects.requireNonNull(importId, "importId");
        try {
            return datasetApi.getDatasetImport(datasetId, importId);
        } catch (ApiException e) {
            throw new QTSError("datasetImport call failed: " + describe(e), e);
        }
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
        try {
            return datasetApi.listDatasets(includeDeleted, collectionId).getDatasets();
        } catch (ApiException e) {
            throw new QTSError("listDatasets call failed: " + describe(e), e);
        }
    }

    /** Move a dataset to a collection or to the root when {@code collectionId} is {@code null}. */
    public DatasetWithLinks moveDataset(String datasetId, String collectionId) {
        Objects.requireNonNull(datasetId, "datasetId");
        try {
            return datasetApi.moveDataset(datasetId, new DatasetMoveRequest().collectionId(collectionId));
        } catch (ApiException e) {
            throw new QTSError("moveDataset call failed: " + describe(e), e);
        }
    }

    /** Create an empty dataset collection. */
    public Collection createCollection(CollectionCreateRequest request) {
        Objects.requireNonNull(request, "request");
        try {
            return datasetApi.createCollection(request);
        } catch (ApiException e) {
            throw new QTSError("createCollection call failed: " + describe(e), e);
        }
    }

    /** List all dataset collections in name order. */
    public List<Collection> getCollections() {
        try {
            return datasetApi.listCollections().getCollections();
        } catch (ApiException e) {
            throw new QTSError("getCollections call failed: " + describe(e), e);
        }
    }

    /** Read one dataset collection and its dataset counts. */
    public Collection getCollection(String collectionId) {
        Objects.requireNonNull(collectionId, "collectionId");
        try {
            return datasetApi.getCollection(collectionId);
        } catch (ApiException e) {
            throw new QTSError("getCollection call failed: " + describe(e), e);
        }
    }

    /** Rename a collection or update its description. */
    public Collection updateCollection(String collectionId, CollectionUpdateRequest request) {
        Objects.requireNonNull(collectionId, "collectionId");
        Objects.requireNonNull(request, "request");
        try {
            return datasetApi.updateCollection(collectionId, request);
        } catch (ApiException e) {
            throw new QTSError("updateCollection call failed: " + describe(e), e);
        }
    }

    /** Delete a collection and move its datasets to the root. */
    public CollectionDeleted deleteCollection(String collectionId) {
        Objects.requireNonNull(collectionId, "collectionId");
        try {
            return datasetApi.deleteCollection(collectionId);
        } catch (ApiException e) {
            throw new QTSError("deleteCollection call failed: " + describe(e), e);
        }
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
        try {
            return datasetApi.getDataset(datasetId);
        } catch (ApiException e) {
            throw new QTSError("dataset call failed: " + describe(e), e);
        }
    }

    /** @deprecated Use {@link #getDataset(String)}. */
    @Deprecated(forRemoval = false)
    public DatasetWithLinks dataset(String datasetId) { return getDataset(datasetId); }

    /** Soft-delete a dataset. Existing runs against it are unaffected. */
    public void deleteDataset(String datasetId) {
        Objects.requireNonNull(datasetId, "datasetId");
        try {
            datasetApi.deleteDataset(datasetId);
        } catch (ApiException e) {
            throw new QTSError("deleteDataset call failed: " + describe(e), e);
        }
    }

    /** Mark a completed presigned upload ready for ingestion and return its ingest job id. */
    public FinalizeDatasetUpload202Response finalizeDatasetUpload(String datasetId, String uploadId) {
        Objects.requireNonNull(datasetId, "datasetId");
        Objects.requireNonNull(uploadId, "uploadId");
        try {
            return datasetApi.finalizeDatasetUpload(datasetId, uploadId);
        } catch (ApiException e) {
            throw new QTSError("finalizeDatasetUpload call failed: " + describe(e), e);
        }
    }

    /** Read an upload's ingest state after it has been finalized. */
    public DatasetUploadState getDatasetUpload(String datasetId, String uploadId) {
        Objects.requireNonNull(datasetId, "datasetId");
        Objects.requireNonNull(uploadId, "uploadId");
        try {
            return datasetApi.getDatasetUpload(datasetId, uploadId);
        } catch (ApiException e) {
            throw new QTSError("datasetUpload call failed: " + describe(e), e);
        }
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
        try {
            return datasetApi.openDatasetUpload(datasetId);
        } catch (ApiException e) {
            throw new QTSError("openDatasetUpload call failed: " + describe(e), e);
        }
    }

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
     * List available exchanges on the platform.
     *
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public List<Exchange> getExchanges() {
        try {
            return exchangeApi.listExchanges();
        } catch (ApiException e) {
            throw new QTSError("exchanges call failed: " + describe(e), e);
        }
    }

    /** @deprecated Use {@link #getExchanges()}. */
    @Deprecated(forRemoval = false)
    public List<Exchange> exchanges() { return getExchanges(); }

    /**
     * List instruments available on the given exchange, including per-data-type
     * coverage (see {@link InstrumentDetail#getCoverage()}) and market info.
     *
     * <p>Unwraps the {@code InstrumentListResponse} HAL envelope returned by the
     * underlying API client and returns just the instrument list.
     *
     * @param exchangeId exchange identifier (e.g. {@code "binance"})
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public List<InstrumentDetail> getInstruments(String exchangeId) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        try {
            return MarketCatalogues.instruments(exchangeApi.listInstruments(exchangeId));
        } catch (ApiException e) {
            throw new QTSError("instruments call failed: " + describe(e), e);
        }
    }

    /** @deprecated Use {@link #getInstruments(String)}. */
    @Deprecated(forRemoval = false)
    public List<InstrumentDetail> instruments(String exchangeId) { return getInstruments(exchangeId); }

    /**
     * List the instruments of one market segment of the given exchange,
     * including per-data-type coverage (see
     * {@link InstrumentDetail#getCoverage()}) and market info.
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
        try {
            return MarketCatalogues.instruments(exchangeApi.listSegmentInstruments(exchangeId, segment));
        } catch (ApiException e) {
            throw new QTSError("instruments call failed: " + describe(e), e);
        }
    }

    /** @deprecated Use {@link #getInstruments(String, String)}. */
    @Deprecated(forRemoval = false)
    public List<InstrumentDetail> instruments(String exchangeId, String segment) {
        return getInstruments(exchangeId, segment);
    }

    /**
     * Read a DEX venue's default protocol pool catalogue. Use each pool's id as the live instrument.
     *
     * @param exchangeId DEX exchange id from {@link #getExchanges()}
     * @return ranked pools; the catalogue is a sample, not every valid pool
     * @throws QTSError on HTTP failure or a CEX catalogue; use {@code getInstruments} for CEX
     */
    public List<PoolDetail> getPools(String exchangeId) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        try {
            return MarketCatalogues.pools(exchangeApi.listInstruments(exchangeId));
        } catch (ApiException e) {
            throw new QTSError("pools call failed: " + describe(e), e);
        }
    }

    /**
     * Read the pools of a DEX protocol. Prices and quote volumes are optional and up to an hour old.
     *
     * @param exchangeId DEX exchange id from {@link #getExchanges()}
     * @param segment protocol from that exchange's segments
     * @return ranked pools with token, fee, liquidity and optional market data
     * @throws QTSError on HTTP failure or a CEX catalogue
     */
    public List<PoolDetail> getPools(String exchangeId, String segment) {
        Objects.requireNonNull(exchangeId, "exchangeId");
        Objects.requireNonNull(segment, "segment");
        try {
            return MarketCatalogues.pools(exchangeApi.listSegmentInstruments(exchangeId, segment));
        } catch (ApiException e) {
            throw new QTSError("pools call failed: " + describe(e), e);
        }
    }

    /**
     * Download a UTC hour of tickers with its media type, timestamp unit and provisional headers.
     *
     * @param exchangeId centralized exchange id
     * @param base base asset
     * @param quote quote asset
     * @param hour UTC hour within the download window, {@code YYYY-MM-DDTHH}
     * @param format binary format; null defaults to Lastra
     * @return unbuffered response, which the caller must close
     * @throws QTSDownloadError on HTTP or transport failure
     */
    public BinaryDownload downloadTickersWithMetadata(
            String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        try {
            return downloads.getTickersHourWithMetadata(exchangeId, base, quote, hour,
                    (format == null ? DownloadFormat.LASTRA : format).wire());
        } catch (ApiException e) {
            throw new QTSDownloadError("tickers download failed: " + describe(e), e);
        }
    }

    /**
     * Download a UTC hour of klines with response metadata; close the returned response.
     *
     * @see #downloadTickersWithMetadata(String, String, String, String, DownloadFormat)
     */
    public BinaryDownload downloadKlinesWithMetadata(
            String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        try {
            return downloads.getKlinesHourWithMetadata(exchangeId, base, quote, hour,
                    (format == null ? DownloadFormat.LASTRA : format).wire());
        } catch (ApiException e) {
            throw new QTSDownloadError("klines download failed: " + describe(e), e);
        }
    }

    /**
     * Download one hour of raw tickers for an instrument as a streaming
     * {@link InputStream}. Defaults to {@link DownloadFormat#LASTRA}; pass
     * {@link DownloadFormat#PARQUET} for on-the-fly Parquet conversion.
     *
     * <p>The caller is responsible for closing the stream — typically via
     * try-with-resources, piping to {@code Files.copy(...)}, or feeding it
     * into a Lastra/Parquet reader.
     *
     * @throws QTSDownloadError on HTTP 4xx/5xx or transport failure
     */
    public InputStream downloadTickers(String exchangeId, String base, String quote, String hour) {
        return downloadTickers(exchangeId, base, quote, hour, DownloadFormat.LASTRA);
    }

    /**
     * Download one hour of raw tickers for an instrument as a streaming
     * {@link InputStream}, requesting the given {@link DownloadFormat}.
     * The 4-argument overload delegates here with
     * {@link DownloadFormat#LASTRA}.
     *
     * @throws QTSDownloadError on HTTP 4xx/5xx or transport failure
     */
    public InputStream downloadTickers(String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        Objects.requireNonNull(format, "format");
        try {
            return downloads.getTickersHour(exchangeId, base, quote, hour, format.wire());
        } catch (ApiException e) {
            throw new QTSDownloadError(
                    "tickers download failed: " + describe(e), e);
        }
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

    /**
     * Download one hour of klines for an instrument as a streaming
     * {@link InputStream}. See {@link #tickers} for semantics.
     *
     * @throws QTSDownloadError on HTTP 4xx/5xx or transport failure
     */
    public InputStream downloadKlines(String exchangeId, String base, String quote, String hour) {
        return downloadKlines(exchangeId, base, quote, hour, DownloadFormat.LASTRA);
    }

    /**
     * Download one hour of klines for an instrument as a streaming
     * {@link InputStream}, requesting the given {@link DownloadFormat}.
     * See {@link #tickers(String, String, String, String, DownloadFormat)}
     * for stream-closing semantics.
     *
     * @throws QTSDownloadError on HTTP 4xx/5xx or transport failure
     */
    public InputStream downloadKlines(String exchangeId, String base, String quote, String hour, DownloadFormat format) {
        Objects.requireNonNull(format, "format");
        try {
            return downloads.getKlinesHour(exchangeId, base, quote, hour, format.wire());
        } catch (ApiException e) {
            throw new QTSDownloadError(
                    "klines download failed: " + describe(e), e);
        }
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

    private static String describe(ApiException e) {
        if (e.getResponseBody() != null && !e.getResponseBody().isBlank()) {
            return "HTTP " + e.getCode() + " — " + e.getResponseBody();
        }
        return "HTTP " + e.getCode();
    }

    /**
     * One-call setup: exchange an API key for a short-lived JWT and return
     * an {@link AuthenticatedClient} that mirrors this SDK's surface
     * (compile / validateStrategy / strategyState / listStrategies /
     * deleteStrategy / getStrategyCode / backtest / backtestResult / sweep /
     * dataset management / exchanges / instruments / tickers / klines) with automatic
     * refresh-on-401.
     *
     * <p>If {@code apikey} is {@code null} or blank, the value is read from
     * the {@code QTSURFER_APIKEY} environment variable.
     *
     * @throws com.qtsurfer.api.sdk.errors.QTSAuthError when no API key is
     *         available or the initial JWT exchange fails.
     */
    public static AuthenticatedClient authenticate(String apikey) {
        return AuthenticatedClient.authenticate(apikey);
    }

    /** Overload accepting an {@link AuthOptions} (base URL, token store, executor). */
    public static AuthenticatedClient authenticate(String apikey, AuthOptions options) {
        return AuthenticatedClient.authenticate(apikey, options);
    }

    /** Overload that reads the API key from {@code QTSURFER_APIKEY}. */
    public static AuthenticatedClient authenticate() {
        return AuthenticatedClient.authenticate();
    }

    /**
     * Open an {@link AuthenticatedClient} whose tokens come from a
     * caller-supplied {@link TokenSource} instead of an API-key exchange.
     * Refresh, retry on {@code 401} and token-store mirroring work as for
     * {@link #authenticate(String, AuthOptions)}; see
     * {@link AuthenticatedClient#withTokenSource(TokenSource, AuthOptions)}.
     *
     * @throws com.qtsurfer.api.sdk.errors.QTSAuthError when the source cannot
     *         supply the initial token.
     */
    public static AuthenticatedClient withTokenSource(TokenSource source, AuthOptions options) {
        return AuthenticatedClient.withTokenSource(source, options);
    }

    /** Overload using {@link AuthOptions#defaults()}. */
    public static AuthenticatedClient withTokenSource(TokenSource source) {
        return AuthenticatedClient.withTokenSource(source);
    }

    /** Start building a {@link QTSurfer} client via the fluent {@link Builder}. */
    public static Builder builder() { return new Builder(); }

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
        try {
            return accountApi.getAccount();
        } catch (ApiException e) {
            throw new QTSError("getAccount call failed: " + describe(e), e);
        }
    }

    /** Read current account storage consumption, including retained signals. */
    public AccountUsage getAccountUsage() {
        try {
            return accountApi.getAccountUsage();
        } catch (ApiException e) {
            throw new QTSError("getAccountUsage call failed: " + describe(e), e);
        }
    }

    /** Start the compiled strategy's live run, optionally returning its secret plain-stream URL. */
    public LiveRunWithStream startLive(String strategyId, StartLiveRequest request) {
        Objects.requireNonNull(strategyId, "strategyId");
        Objects.requireNonNull(request, "request");
        try {
            return liveExecutionApi.startLive(strategyId, request);
        } catch (ApiException e) {
            throw new QTSError("startLive call failed: " + describe(e), e);
        }
    }

    /**
     * Attach a market-data source to a live run without stopping it.
     *
     * <p>The source takes effect at the returned market position. The response is an acceptance,
     * not proof that the source is attached; inspect {@link #getLiveRun(String)} until its
     * attachment state is {@code ATTACHED} or {@code REFUSED}.
     *
     * @param runId the caller-owned live run
     * @param request source, optional warmup, and optional idempotency reference
     * @return the accepted attachment and its effective market position
     */
    public LiveAttachmentAccepted attachLiveSource(String runId, AttachLiveSourceRequest request) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(request, "request");
        try {
            return liveExecutionApi.attachLiveSource(runId, request);
        } catch (ApiException e) {
            throw new QTSError("attachLiveSource call failed: " + describe(e), e);
        }
    }

    /**
     * Detach a source from a live run without stopping it.
     *
     * <p>The returned state is normally {@code DETACHING}; inspect {@link #getLiveRun(String)}
     * to confirm when it becomes {@code DETACHED}. Detaching the last source leaves the run
     * waiting for another source.
     *
     * @param runId the caller-owned live run
     * @param attachmentId attachment returned by {@link #attachLiveSource(String, AttachLiveSourceRequest)}
     * @return the accepted detach and its effective market position
     */
    public LiveAttachmentAccepted detachLiveSource(String runId, String attachmentId) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(attachmentId, "attachmentId");
        try {
            return liveExecutionApi.detachLiveSource(runId, attachmentId);
        } catch (ApiException e) {
            throw new QTSError("detachLiveSource call failed: " + describe(e), e);
        }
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
        return PaperReads.read("getLiveRunPaper", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperWithHttpInfo(runId, ifNoneMatch));
    }

    /** Read one equity curve, using the previous ETag when available. */
    public PaperSnapshot<LivePaperEquityCurve> getLiveRunPaperEquity(String runId, LivePaperEquityQuery query, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return PaperReads.read("getLiveRunPaperEquity", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperEquityWithHttpInfo(
                        runId, ifNoneMatch, query.currency(), null, query.instrument(), value(query.measure()),
                        query.sinceMs(), query.outMode(), query.resample(), query.differential(), query.limit(), query.cursor()), GetLiveRunPaperEquity200Response::getLivePaperEquityCurve);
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
        return PaperReads.read("getLiveRunPaperEquityCurves", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperEquityWithHttpInfo(
                        runId, ifNoneMatch, query.currency(), String.join(",", instruments), null, value(query.measure()),
                        query.sinceMs(), query.outMode(), query.resample(), query.differential(), null, null), GetLiveRunPaperEquity200Response::getLivePaperEquityCurves);
    }

    /** Read paper totals in their respective quote currencies. */
    public PaperSnapshot<LivePaperSummary> getLiveRunPaperSummary(String runId, String windows, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return PaperReads.read("getLiveRunPaperSummary", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperSummaryWithHttpInfo(runId, ifNoneMatch, windows));
    }

    /** Read a page of a run's paper instruments. */
    public PaperSnapshot<LivePaperInstrumentList> getLiveRunPaperInstruments(String runId, PaperInstrumentsQuery query, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return PaperReads.read("getLiveRunPaperInstruments", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperInstrumentsWithHttpInfo(
                        runId, ifNoneMatch, query.sort(), query.order(), query.currency(), query.instrument(),
                        query.open(), query.minTrades(), query.windows(), query.limit(), query.cursor()));
    }

    /** Read realized PnL and trading outcomes by interval. */
    public PaperSnapshot<LivePaperPnl> getLiveRunPaperPnl(String runId, String interval, Long sinceMs, Long untilMs, String currency,
            String instrument, String ifNoneMatch) {
        Objects.requireNonNull(runId, "runId");
        return PaperReads.read("getLiveRunPaperPnl", ifNoneMatch,
                () -> liveExecutionApi.getLiveRunPaperPnlWithHttpInfo(runId, ifNoneMatch, interval, sinceMs, untilMs, currency, instrument));
    }

    /** Read paper totals across runs by run, strategy, or instrument. */
    public PaperSnapshot<LivePaperRunsSummary> getLivePaperRunsSummary(String groupBy, PaperRunsQuery query, String ifNoneMatch) {
        return PaperReads.read("getLivePaperRunsSummary", ifNoneMatch,
                () -> liveExecutionApi.getLivePaperRunsSummaryWithHttpInfo(
                        ifNoneMatch, groupBy, query.runId(), query.strategyId(), query.state(),
                        query.sinceMs(), query.currency(), query.limit(), query.cursor()));
    }

    /** Read a page of paper accounts across owned runs. */
    public PaperSnapshot<LivePaperAccountList> getLivePaperAccounts(PaperRunsQuery query, String ifNoneMatch) {
        return PaperReads.read("getLivePaperAccounts", ifNoneMatch,
                () -> liveExecutionApi.getLivePaperAccountsWithHttpInfo(
                        ifNoneMatch, query.runId(), query.strategyId(), query.state(), query.sinceMs(),
                        query.currency(), query.limit(), query.cursor()));
    }

    /** Read aggregate paper curves or a page of per-account curves. */
    public PaperSnapshot<LivePaperCurvesAcrossRuns> getLivePaperCurvesAcrossRuns(PaperCurvesQuery query, String ifNoneMatch) {
        PaperRunsQuery runs = query.runs();
        return PaperReads.read("getLivePaperCurvesAcrossRuns", ifNoneMatch,
                () -> liveExecutionApi.getLivePaperCurvesAcrossRunsWithHttpInfo(
                        ifNoneMatch, query.groupBy(), runs.runId(), runs.strategyId(), runs.state(), runs.sinceMs(),
                        runs.currency(), query.interval(), query.fromMs(), query.untilMs(), query.points(),
                        runs.limit(), runs.cursor()));
    }

    /** Read the recorded signal files for a live attachment. */
    public LiveAttachmentSignals getLiveAttachmentSignals(String runId, String attachmentId) {
        try {
            return liveExecutionApi.getLiveAttachmentSignals(runId, attachmentId);
        } catch (ApiException e) {
            throw new QTSError("getLiveAttachmentSignals call failed: " + describe(e), e);
        }
    }

    /** Remove recorded signal files for a live attachment. */
    public LiveAttachmentSignals deleteLiveAttachmentSignals(String runId, String attachmentId) {
        try {
            return liveExecutionApi.deleteLiveAttachmentSignals(runId, attachmentId);
        } catch (ApiException e) {
            throw new QTSError("deleteLiveAttachmentSignals call failed: " + describe(e), e);
        }
    }

    /** Read a page of listing events subject to the account's plan delay. */
    public ExchangeListingPage getExchangeListings(String exchangeId, MarketListingsQuery query) {
        try {
            return exchangeApi.listExchangeListings(exchangeId, query.segment(), query.kind(),
                    query.symbol(), query.sinceMs(), query.cursor(), query.limit());
        } catch (ApiException e) {
            throw new QTSError("getExchangeListings call failed: " + describe(e), e);
        }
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

    /** Read a strategy's live run, including its plain-stream URL while it is active. */
    public LiveRunWithStream getLive(String strategyId) {
        Objects.requireNonNull(strategyId, "strategyId");
        try {
            return liveExecutionApi.getLive(strategyId);
        } catch (ApiException e) {
            throw new QTSError("getLive call failed: " + describe(e), e);
        }
    }

    /** Read one caller-owned live run by its canonical run id. */
    public LiveRunDetail getLiveRun(String runId) {
        Objects.requireNonNull(runId, "runId");
        try {
            return liveExecutionApi.getLiveRun(runId, null);
        } catch (ApiException e) {
            throw new QTSError("getLiveRun call failed: " + describe(e), e);
        }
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
        try {
            return liveExecutionApi.listLiveRunDeliveries(runId, status, cursor, limit);
        } catch (ApiException e) {
            throw new QTSError("getLiveRunDeliveries call failed: " + describe(e), e);
        }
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
        try {
            return liveExecutionApi.listLiveRunInstruments(runId, cursor, limit);
        } catch (ApiException e) {
            throw new QTSError("getLiveRunInstruments call failed: " + describe(e), e);
        }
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
        try {
            return liveExecutionApi.listLiveRunTrades(runId, instrument, instrumentId, cursor, limit);
        } catch (ApiException e) {
            throw new QTSError("getLiveRunTrades call failed: " + describe(e), e);
        }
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
        try {
            return liveExecutionApi.rotateLiveStream(runId);
        } catch (ApiException e) {
            throw new QTSError("rotateLiveStream call failed: " + describe(e), e);
        }
    }

    /** Revoke a run's plain-stream URL permanently. */
    public LiveStreamRevoked revokeLiveStream(String runId) {
        Objects.requireNonNull(runId, "runId");
        try {
            return liveExecutionApi.revokeLiveStream(runId);
        } catch (ApiException e) {
            throw new QTSError("revokeLiveStream call failed: " + describe(e), e);
        }
    }

    /** Stop a strategy's active live run. */
    public LiveRun stopLive(String strategyId) {
        Objects.requireNonNull(strategyId, "strategyId");
        try {
            return liveExecutionApi.stopLive(strategyId);
        } catch (ApiException e) {
            throw new QTSError("stopLive call failed: " + describe(e), e);
        }
    }

    /** List publicly visible live runs. */
    public PublicLiveListResponse listPublicLive(String cursor, Integer limit) {
        try {
            return liveExecutionApi.listPublicLive(cursor, limit);
        } catch (ApiException e) {
            throw new QTSError("listPublicLive call failed: " + describe(e), e);
        }
    }

    /** List the authenticated account's live runs, newest first. */
    public LiveListResponse listLive(String cursor, Integer limit) {
        try {
            return liveExecutionApi.listLive(cursor, limit);
        } catch (ApiException e) {
            throw new QTSError("listLive call failed: " + describe(e), e);
        }
    }

    /** Update mutable metadata for a live run. */
    public LiveRunCompact updateLive(String runId, UpdateLiveRequest request) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(request, "request");
        try {
            return liveExecutionApi.updateLive(runId, request);
        } catch (ApiException e) {
            throw new QTSError("updateLive call failed: " + describe(e), e);
        }
    }

    /** Update live parameters without opening a WebSocket connection. */
    public LiveParamsUpdateResult updateLiveParams(String runId, UpdateLiveParamsRequest request) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(request, "request");
        try {
            return liveExecutionApi.updateLiveParams(runId, request);
        } catch (ApiException e) {
            throw new QTSError("updateLiveParams call failed: " + describe(e), e);
        }
    }

    /** Connect to one run's real-time signal channel using this client's bearer token. */
    public CompletableFuture<LiveConnection> connectLive(String runId, LiveConnectionOptions options) {
        return LiveConnection.connect(runId, options, () -> {
            try {
                LiveConnectionToken token = liveExecutionApi.mintLiveConnectionToken();
                if (token == null || token.getToken() == null) {
                    throw new QTSError("mintLiveConnectionToken returned an empty token");
                }
                return token.getToken();
            } catch (ApiException error) {
                throw new QTSError("mintLiveConnectionToken call failed: " + describe(error), error);
            }
        });
    }

    /** Update live strategy parameters through the SDK request builder. */
    public LiveParamsUpdateResult updateLiveParams(String runId, UpdateLiveParamsRequestBuilder request) {
        Objects.requireNonNull(request, "request");
        return updateLiveParams(runId, request.build());
    }

    /** Send a transient command to a running strategy without restarting the run. */
    public LiveCommandResult sendLiveCommand(String runId, SendLiveCommandRequest request) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(request, "request");
        try {
            return liveExecutionApi.sendLiveCommand(runId, request);
        } catch (ApiException e) {
            throw new QTSError("sendLiveCommand call failed: " + describe(e), e);
        }
    }

    /** Send a transient command using the SDK's fluent request builder. */
    public LiveCommandResult sendLiveCommand(String runId, LiveCommandRequestBuilder request) {
        Objects.requireNonNull(request, "request");
        return sendLiveCommand(runId, request.build());
    }

    /** Read one oldest-first page of retained live signals. */
    public LiveSignalPage getLiveSignals(
            String runId, Long sinceMs, String instrument, String cursor, Integer limit) {
        return getLiveSignals(runId, new LiveSignalsQuery(sinceMs, instrument, null, cursor, limit));
    }

    /** Read one page of retained signals in the requested order using typed query options. */
    public LiveSignalPage getLiveSignals(String runId, LiveSignalsQuery query) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(query, "query");
        try {
            return liveExecutionApi.getLiveRunSignals(runId, query.sinceMs(), query.instrument(),
                    query.type(), query.instrumentId(), query.kind(), query.order(),
                    query.cursor(), query.limit());
        } catch (ApiException e) {
            if (e.getCode() == 410) throw new QTSLiveSignalCursorExpiredError(e);
            throw new QTSError("getLiveSignals call failed: " + describe(e), e);
        }
    }

    /** Continue a retained-signal page without requiring callers to parse its HAL link. */
    public Optional<LiveSignalPage> getNextLiveSignals(String runId, LiveSignalPage page) {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(page, "page");
        return LivePageLinks.continuation(page.getLinks()).map(parameters -> getLiveSignals(runId,
                new LiveSignalsQuery(parseLong(parameters.get("sinceMs")), parameters.get("instrument"),
                        parameters.get("type"), parameters.get("cursor"), parseInteger(parameters.get("limit")),
                        parameters.get("instrumentId"), parameters.get("kind"), parameters.get("order"))));
    }

    private static Long parseLong(String value) { return value == null ? null : Long.valueOf(value); }
    private static Integer parseInteger(String value) { return value == null ? null : Integer.valueOf(value); }
    private static Boolean parseBoolean(String value) { return value == null ? null : Boolean.valueOf(value); }

    public static final class Builder {
        private final QTSurferOptions.Builder delegate = QTSurferOptions.builder();

        public Builder baseUrl(String baseUrl) { delegate.baseUrl(baseUrl); return this; }
        public Builder baseUrl(URI baseUrl) { delegate.baseUrl(baseUrl); return this; }
        public Builder token(String token) { delegate.token(token); return this; }
        public Builder httpClient(HttpClient httpClient) { delegate.httpClient(httpClient); return this; }
        public Builder executor(ExecutorService executor) { delegate.executor(executor); return this; }

        public QTSurfer build() {
            QTSurferOptions opts = delegate.build();
            ApiClient apiClient = ApiClients.create();
            apiClient.updateBaseUri(opts.baseUrl().toString());
            if (opts.token() != null) {
                String bearer = "Bearer " + opts.token();
                apiClient.setRequestInterceptor(b -> b.header("Authorization", bearer));
            }
            BacktestingApi backtestingApi = new BacktestingApi(apiClient);
            ExecutorService exec = opts.executor() != null ? opts.executor() : ForkJoinPool.commonPool();
            HttpStrategyCompileClient compileClient = new HttpStrategyCompileClient(apiClient);
            BacktestWorkflow workflow = new BacktestWorkflow(compileClient, backtestingApi, exec);
            SweepWorkflow sweeps = new SweepWorkflow(compileClient, backtestingApi, exec);
            return new QTSurfer(opts, workflow, sweeps, new ExchangeBinaryDownloads(apiClient),
                    new ExchangeApi(apiClient), new StrategyApi(apiClient), new DatasetApi(apiClient),
                    new AccountApi(apiClient), new LiveExecutionApi(apiClient));
        }
    }
}
