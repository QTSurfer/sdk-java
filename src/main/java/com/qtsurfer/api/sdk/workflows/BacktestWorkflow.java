package com.qtsurfer.api.sdk.workflows;

import com.qtsurfer.api.client.api.BacktestingApi;
import com.qtsurfer.api.client.model.AcceptedJob;
import com.qtsurfer.api.client.model.BacktestJobResult;
import com.qtsurfer.api.client.model.DataSourceType;
import com.qtsurfer.api.client.model.ExecuteBacktestRequest;
import com.qtsurfer.api.client.model.ScalarStrategyParamValue;
import com.qtsurfer.api.client.model.EquityCurveOutMode;
import com.qtsurfer.api.client.model.EquityCurveResult;
import com.qtsurfer.api.client.model.JobState;
import com.qtsurfer.api.client.model.PrepareAccepted;
import com.qtsurfer.api.client.model.PrepareRequest;
import com.qtsurfer.api.client.model.ResultMap;
import com.qtsurfer.api.sdk.Backtest;
import com.qtsurfer.api.sdk.Backtest.State;
import com.qtsurfer.api.sdk.BacktestOptions;
import com.qtsurfer.api.sdk.BacktestOutcome;
import com.qtsurfer.api.sdk.BacktestProgress;
import com.qtsurfer.api.sdk.BacktestRequest;
import com.qtsurfer.api.sdk.BacktestStage;
import com.qtsurfer.api.sdk.CompiledStrategy;
import com.qtsurfer.api.sdk.Strategy;
import com.qtsurfer.api.sdk.errors.QTSCanceledError;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSExecutionError;
import com.qtsurfer.api.sdk.errors.QTSStrategyCompileError;
import com.qtsurfer.api.sdk.internal.ApiCalls;
import com.qtsurfer.api.sdk.internal.BacktestOutcomes;
import com.qtsurfer.api.sdk.internal.Polling;
import com.qtsurfer.api.sdk.internal.Preparation;
import com.qtsurfer.api.sdk.internal.StatusNormalizer;
import com.qtsurfer.api.sdk.internal.StatusNormalizer.Normalized;
import com.qtsurfer.api.sdk.internal.StrategyCompileClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.qtsurfer.api.sdk.internal.AttachContexts;

import java.util.Objects;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.SubmissionPublisher;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Orchestrates compile → prepare → execute over {@code com.qtsurfer:api-client}.
 * Exposes the flow as three composable async primitives:
 * {@link #compile}, {@link #submitExecution}, and the shortcut {@link #runFull}.
 */
public final class BacktestWorkflow {

    private static final Logger log = LoggerFactory.getLogger(Backtest.class);
    private static final DataSourceType TICKER = DataSourceType.TICKER;

    private final StrategyCompileClient strategyClient;
    private final BacktestingApi backtestingApi;
    private final Executor executor;

    public BacktestWorkflow(
            StrategyCompileClient strategyClient,
            BacktestingApi backtestingApi,
            Executor executor) {
        this.strategyClient = Objects.requireNonNull(strategyClient, "strategyClient");
        this.backtestingApi = Objects.requireNonNull(backtestingApi, "backtestingApi");
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    /** Compile a strategy (synchronous on the wire) and return its handle. */
    public CompletableFuture<Strategy> compile(String source, BacktestOptions opts) {
        BacktestOptions safeOpts = opts != null ? opts : BacktestOptions.defaults();
        return CompletableFuture.supplyAsync(() -> {
            emit(safeOpts.onProgress(), new BacktestProgress(BacktestStage.COMPILING, null));
            CompiledStrategy compiled = compileStrategy(source);
            return new Strategy(compiled, this);
        }, executor);
    }

    /**
     * Prepare + submit execute for the given strategy. Returns a {@link Backtest}
     * once the execute request has been accepted; polling of the execution
     * continues in the background to feed progress events and resolve
     * {@link Backtest#await()}.
     */
    public CompletableFuture<Backtest> submitExecution(
            Strategy strategy, BacktestRequest req, BacktestOptions opts) {
        BacktestOptions safeOpts = opts != null ? opts : BacktestOptions.defaults();

        return CompletableFuture.supplyAsync(() -> {
            emit(safeOpts.onProgress(), new BacktestProgress(BacktestStage.PREPARING, null));
            PrepareAccepted prepared = prepareData(req, safeOpts);
            String prepareJobId = prepared.getJobId();

            emit(safeOpts.onProgress(), new BacktestProgress(BacktestStage.EXECUTING, null));
            AcceptedJob accepted = call(
                    () -> backtestingApi.executeBacktest(req.exchangeId(), req.type(), buildExecuteBody(req, strategy, prepareJobId)),
                    "Execute submission failed",
                    QTSExecutionError::new);
            if (accepted == null || accepted.getJobId() == null) {
                throw new QTSExecutionError("Missing jobId in execute response");
            }
            return buildJob(accepted.getJobId(), prepared.getCadence(), strategy, req, safeOpts);
        }, executor);
    }

    /** v0.1-compat shortcut: compile + prepare + execute + await, as a single future. */
    public CompletableFuture<ResultMap> runFull(BacktestRequest req, BacktestOptions opts) {
        return compile(req.strategy(), opts)
                .thenCompose(s -> submitExecution(s, req, opts))
                .thenCompose(Backtest::await);
    }

    /**
     * Read an execute job's result as the platform holds it right now, without
     * running or re-running anything.
     *
     * <p>Classified through {@link BacktestOutcomes}, which applies the same
     * {@link StatusNormalizer} rule this class's own poll stops on: the read
     * and the poll agree on what a status means because they ask the same
     * question of the same helper.
     *
     * <p>Nothing here raises for a run that ended badly. The poll converts
     * {@code FAILED} and {@code ABORTED} into exceptions because a
     * {@code backtest(...)} caller asked for a result and is not getting one;
     * a caller who asked what happened to a job <em>is</em> getting an answer,
     * so it travels in the return value.
     *
     * @param exchangeId the exchange the run was submitted against
     * @param jobId      the execute job id
     * @return what the platform has to say about the run
     * @throws QTSError on HTTP 4xx/5xx or transport failure — a plain
     *                  {@link QTSError}, not the {@link QTSExecutionError} the
     *                  poll raises, because nothing this read can raise is
     *                  about an execution any more
     */
    public BacktestOutcome readResult(String exchangeId, String jobId) {
        return readResult(exchangeId, TICKER, jobId);
    }

    /**
     * {@link #readResult(String, String)} for a run of the given data type: a run is addressed by
     * its exchange, its type and its job id, and a kline run is not found under the ticker route.
     */
    public BacktestOutcome readResult(String exchangeId, DataSourceType type, String jobId) {
        return BacktestOutcomes.of(readJobResult(exchangeId, type, jobId, QTSError::new));
    }

    /** Read a retained sweep trial curve without starting or polling a sweep. */
    public EquityCurveResult getSweepRunEquityCurve(
            String exchangeId, String requestId, String sweepId, int runIx,
            EquityCurveOutMode outMode, Integer resample, Boolean differential) {
        return getSweepRunEquityCurve(
                exchangeId, TICKER, requestId, sweepId, runIx, outMode, resample, differential);
    }

    /** {@link #getSweepRunEquityCurve(String, String, String, int, EquityCurveOutMode, Integer, Boolean)} for a sweep of the given data type. */
    public EquityCurveResult getSweepRunEquityCurve(
            String exchangeId, DataSourceType type, String requestId, String sweepId, int runIx,
            EquityCurveOutMode outMode, Integer resample, Boolean differential) {
        return call(
                () -> backtestingApi.getSweepRunEquityCurve(
                        exchangeId, type, requestId, sweepId, runIx,
                        outMode, resample, differential),
                "Sweep equity curve request failed",
                QTSError::new);
    }

    /**
     * One read of the execute-result resource. Both the background poll and
     * {@link #readResult} go through here, so the route is encoded in exactly
     * one place. Returns the whole response because the poll needs the state
     * the unwrapped result does not carry.
     *
     * <p>The error type is the caller's to choose, and it is the one thing the
     * two paths do not share. A transport fault under the poll is the execute
     * stage of a run in progress failing, which is what
     * {@link QTSExecutionError} means; the same fault under a standalone read
     * is just a read that did not arrive.
     */
    private BacktestJobResult readJobResult(
            String exchangeId,
            DataSourceType type,
            String jobId,
            java.util.function.BiFunction<String, Throwable, ? extends QTSError> errorCtor) {
        return call(
                () -> backtestingApi.getBacktestResult(exchangeId, type, jobId),
                "Execution result request failed",
                errorCtor);
    }

    private ExecuteBacktestRequest buildExecuteBody(
            BacktestRequest req, Strategy strategy, String prepareJobId) {
        ExecuteBacktestRequest body = new ExecuteBacktestRequest()
                .prepareJobId(prepareJobId)
                .strategyId(strategy.id())
                .offset(req.offset())
                .attachDelay(req.attachDelay());
        if (req.storeSignals() != null) {
            body.storeSignals(req.storeSignals());
        }
        if (req.equityCurve() != null) {
            body.equityCurve(req.equityCurve());
        }
        if (req.baseConfig() != null) {
            body.baseConfig(req.baseConfig());
        }
        if (!req.params().isEmpty()) {
            body.params(wireParams(req.params()));
        }
        // The generated body starts with an empty map and would send {} for every request; the
        // platform reads that as no data, but a request without notice data should stay as it was.
        body.attachContext(AttachContexts.wire(req.attachContext()));
        return body;
    }

    private static Map<String, ScalarStrategyParamValue> wireParams(Map<String, Object> params) {
        Map<String, ScalarStrategyParamValue> wire = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean bool) {
                wire.put(entry.getKey(), new ScalarStrategyParamValue(bool));
            } else if (value instanceof String string) {
                wire.put(entry.getKey(), new ScalarStrategyParamValue(string));
            } else if (value instanceof Number number) {
                try {
                    wire.put(entry.getKey(), new ScalarStrategyParamValue(new BigDecimal(number.toString())));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("params numbers must be finite decimal values", e);
                }
            } else {
                throw new IllegalArgumentException("params values must be numbers, strings, or booleans");
            }
        }
        return wire;
    }

    private Backtest buildJob(
            String executeJobId, String cadence, Strategy strategy, BacktestRequest req,
            BacktestOptions opts) {
        SubmissionPublisher<BacktestProgress> publisher = new SubmissionPublisher<>(executor, 16);
        AtomicReference<State> state = new AtomicReference<>(State.EXECUTING);
        CompletableFuture<ResultMap> resultFuture = new CompletableFuture<>();

        // Relay internal progress through the publisher AND the user's Consumer.
        Consumer<BacktestProgress> progressSink = p -> {
            emit(opts.onProgress(), p);
            publisher.submit(p);
        };

        Runnable cancelHook = () -> {
            resultFuture.cancel(true);
            try {
                backtestingApi.cancelBacktest(req.exchangeId(), req.type(), executeJobId);
            } catch (Exception ignore) {
                // Best effort
            }
            publisher.close();
        };

        CompletableFuture.supplyAsync(
                () -> pollExecution(executeJobId, req, opts, progressSink),
                executor
        ).whenComplete((resultMap, err) -> {
            try {
                if (err != null) {
                    Throwable cause = unwrap(err);
                    if (cause instanceof QTSCanceledError || resultFuture.isCancelled()) {
                        state.compareAndSet(State.EXECUTING, State.CANCELED);
                    } else {
                        state.compareAndSet(State.EXECUTING, State.FAILED);
                    }
                    resultFuture.completeExceptionally(cause);
                    publisher.closeExceptionally(cause);
                } else {
                    state.compareAndSet(State.EXECUTING, State.COMPLETED);
                    resultFuture.complete(resultMap);
                    publisher.close();
                }
            } catch (Throwable t) {
                log.warn("Job finalization raised", t);
            }
        });

        return new Backtest(executeJobId, cadence, strategy, resultFuture, publisher, state, cancelHook);
    }

    private ResultMap pollExecution(
            String executeJobId,
            BacktestRequest req,
            BacktestOptions opts,
            Consumer<BacktestProgress> progressSink) {

        BacktestJobResult finalResult = poll(
                BacktestStage.EXECUTING,
                opts,
                percent -> progressSink.accept(new BacktestProgress(BacktestStage.EXECUTING, percent)),
                () -> readJobResult(req.exchangeId(), req.type(), executeJobId, QTSExecutionError::new),
                r -> StatusNormalizer.normalize(statusOf(r)) == Normalized.IN_PROGRESS);

        Normalized norm = StatusNormalizer.normalize(statusOf(finalResult));
        if (norm == Normalized.FAILED) {
            throw new QTSExecutionError(statusDetailOrDefault(finalResult.getState().getStatusDetail(), "Execution failed"));
        }
        if (norm == Normalized.ABORTED) {
            throw new QTSCanceledError("Execution aborted");
        }
        ResultMap results = finalResult.getResults();
        log.info("Execution result for job {}: state={} instrument={} strategyId={} pnl={} trades={}",
                executeJobId,
                statusOf(finalResult),
                results != null ? results.getInstrument() : null,
                results != null ? results.getStrategyId() : null,
                results != null ? results.getPnlTotal() : null,
                results != null ? results.getTotalTrades() : null);
        return results;
    }

    private CompiledStrategy compileStrategy(String source) {
        CompiledStrategy compiled = strategyClient.compileDetails(source);
        // Mockito test doubles made before compile metadata existed return null for the new
        // default method; preserve the original compile seam for those callers.
        if (compiled == null) {
            compiled = new CompiledStrategy(strategyClient.compile(source), java.util.List.of());
        }
        String strategyId = compiled.id();
        if (strategyId == null || strategyId.isBlank()) {
            throw new QTSStrategyCompileError("Compile response missing strategyId");
        }
        return compiled;
    }

    private PrepareAccepted prepareData(BacktestRequest req, BacktestOptions opts) {
        PrepareRequest body = new PrepareRequest()
                .from(req.from())
                .to(req.to());
        // Without a cadence the platform prepares at the default of the plan, as before the field existed.
        if (req.cadence() != null) {
            body.cadence(req.cadence());
        }
        if (req.instrument() != null) {
            body.instrument(req.instrument());
        }
        if (req.datasetId() != null) {
            body.datasetId(req.datasetId());
        }
        if (req.datasetVersionId() != null) {
            body.datasetVersionId(req.datasetVersionId());
        }
        return Preparation.prepare(
                backtestingApi, req.exchangeId(), req.type(), body,
                opts.pollInterval(), opts.maxPollInterval(), opts.timeout(),
                percent -> emit(opts.onProgress(), new BacktestProgress(BacktestStage.PREPARING, percent)),
                // Surface the backend's coverage ratio for the prepared window (spec 0.98.0) on the
                // final PREPARING event, so callers can react to a partially-covered range.
                state -> emit(opts.onProgress(),
                        new BacktestProgress(BacktestStage.PREPARING, 100.0, state.getCoverageRatio())));
    }

    private <T> T poll(
            BacktestStage stage,
            BacktestOptions opts,
            Consumer<Double> onPercent,
            Supplier<T> fetch,
            Predicate<T> retryWhile) {

        return Polling.poll(
                stage.toString(),
                opts.pollInterval(), opts.maxPollInterval(), opts.timeout(),
                fetch,
                retryWhile,
                result -> {
                    if (onPercent == null) return;
                    Double percent = extractPercent(result);
                    if (percent != null) onPercent.accept(percent);
                });
    }

    private static Double extractPercent(Object result) {
        if (result instanceof BacktestJobResult bjr && bjr.getState() != null) {
            return Polling.percent(bjr.getState().getSize(), bjr.getState().getCompleted());
        }
        return null;
    }

    private static void emit(Consumer<BacktestProgress> sink, BacktestProgress p) {
        if (sink == null) return;
        try {
            sink.accept(p);
        } catch (RuntimeException e) {
            log.warn("onProgress callback threw", e);
        }
    }

    private static String statusDetailOrDefault(String detail, String fallback) {
        return (detail == null || detail.isBlank()) ? fallback : detail;
    }

    /**
     * Status of an execute-result response, or {@code null} when it carries no state.
     *
     * <p>The API answers {@code 202} with an empty body when a job is known but its result is not
     * readable yet, so {@code getState()} is legitimately null on a successful response. Reading
     * the status through this instead of dereferencing directly is what keeps a 202 a poll:
     * {@link StatusNormalizer#normalize} maps null to {@code IN_PROGRESS}, so the loop asks again
     * under its existing timeout.
     *
     * <p>Dereferencing directly does not fail loudly, which is why this is easy to reintroduce.
     * The {@code NullPointerException} is raised inside Failsafe's result predicate, where it is
     * swallowed: the retry simply does not match, the poll <em>ends</em>, and the caller is handed
     * a null {@code ResultMap} — the same "finished, and I could not find it" trap the 202 exists
     * to prevent, moved to the client side. Verified by reverting this guard: the regression test
     * fails with a null result, not with a visible NPE.
     */
    private static JobState.StatusEnum statusOf(BacktestJobResult result) {
        return result == null || result.getState() == null ? null : result.getState().getStatus();
    }

    private static Throwable unwrap(Throwable t) {
        if (t instanceof java.util.concurrent.CompletionException && t.getCause() != null) {
            return t.getCause();
        }
        return t;
    }

    private static <T, E extends QTSError> T call(
            ApiCalls.ApiCall<T> call,
            String message,
            java.util.function.BiFunction<String, Throwable, E> errorCtor) {
        return ApiCalls.call(call, message, errorCtor);
    }
}
