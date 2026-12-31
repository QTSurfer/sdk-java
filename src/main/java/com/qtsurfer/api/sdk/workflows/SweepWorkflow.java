package com.qtsurfer.api.sdk.workflows;

import com.qtsurfer.api.client.api.BacktestingApi;
import com.qtsurfer.api.client.model.BacktestList;
import com.qtsurfer.api.client.model.DataSourceType;
import com.qtsurfer.api.client.model.SweepGroupValidation;
import com.qtsurfer.api.client.model.ExecuteSweepAccepted;
import com.qtsurfer.api.client.model.ExecuteSweepGroupAccepted;
import com.qtsurfer.api.client.model.ExecuteSweepGroupRequest;
import com.qtsurfer.api.client.model.ExecuteSweepGroupResult;
import com.qtsurfer.api.client.model.ExecuteSweepGroupResultProgress;
import com.qtsurfer.api.client.model.ExecuteSweepRequest;
import com.qtsurfer.api.client.model.ExecuteSweepResult;
import com.qtsurfer.api.client.model.PrepareAccepted;
import com.qtsurfer.api.client.model.PrepareRequest;
import com.qtsurfer.api.client.model.SweepAxis;
import com.qtsurfer.api.client.model.SweepProgress;
import com.qtsurfer.api.client.model.SweepSensitivity;
import com.qtsurfer.api.client.model.SweepValidation;
import com.qtsurfer.api.client.model.SweepSpecRequest;
import com.qtsurfer.api.client.model.WalkForwardRequest;
import com.qtsurfer.api.sdk.BacktestStage;
import com.qtsurfer.api.sdk.ParamAxis;
import com.qtsurfer.api.sdk.Sweep;
import com.qtsurfer.api.sdk.Sweep.State;
import com.qtsurfer.api.sdk.SweepGroup;
import com.qtsurfer.api.sdk.SweepGroupOptions;
import com.qtsurfer.api.sdk.SweepGroupProgressEvent;
import com.qtsurfer.api.sdk.BacktestHistoryQuery;
import com.qtsurfer.api.sdk.SweepGroupRequest;
import com.qtsurfer.api.sdk.SweepObjective;
import com.qtsurfer.api.sdk.SweepOptions;
import com.qtsurfer.api.sdk.SweepOrder;
import com.qtsurfer.api.sdk.SweepProgressEvent;
import com.qtsurfer.api.sdk.SweepRanking;
import com.qtsurfer.api.sdk.SweepRequest;
import com.qtsurfer.api.sdk.SweepSampler;
import com.qtsurfer.api.sdk.WalkForwardSpec;
import com.qtsurfer.api.sdk.errors.QTSCanceledError;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSExecutionError;
import com.qtsurfer.api.sdk.errors.QTSStrategyCompileError;
import com.qtsurfer.api.sdk.internal.ApiCalls;
import com.qtsurfer.api.sdk.internal.Polling;
import com.qtsurfer.api.sdk.internal.Preparation;
import com.qtsurfer.api.sdk.internal.StatusNormalizer;
import com.qtsurfer.api.sdk.internal.StatusNormalizer.Normalized;
import com.qtsurfer.api.sdk.internal.StrategyCompileClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.qtsurfer.api.sdk.internal.AttachContexts;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.SubmissionPublisher;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/**
 * Orchestrates compile → prepare → executeSweep over
 * {@code com.qtsurfer:api-client}, and polls the leaderboard until the sweep
 * stops advancing. Sibling of {@link BacktestWorkflow}, sharing its prepare
 * stage and its polling loop. It also runs a sweep group, which has no prepare
 * stage: see {@link #submitGroup(SweepGroupRequest, SweepGroupOptions)}.
 *
 * <p><strong>One call, not composable stages, and deliberately so.</strong> The
 * execute-sweep endpoint is addressed by the id of an already-prepared dataset,
 * so a stage-level API would hand dataset lifecycle to the caller for no gain.
 * Preparing is idempotent — the same instrument and window always resolve to
 * the same job — so preparing on every sweep duplicates no work.
 */
public final class SweepWorkflow {

    private static final Logger log = LoggerFactory.getLogger(Sweep.class);

    private final StrategyCompileClient strategyClient;
    private final BacktestingApi backtestingApi;
    private final Executor executor;

    /**
     * @param strategyClient  compiles strategy source
     * @param backtestingApi  the generated backtesting api
     * @param executor        runs the submission and the background poll
     */
    public SweepWorkflow(
            StrategyCompileClient strategyClient,
            BacktestingApi backtestingApi,
            Executor executor) {
        this.strategyClient = Objects.requireNonNull(strategyClient, "strategyClient");
        this.backtestingApi = Objects.requireNonNull(backtestingApi, "backtestingApi");
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    /**
     * Compile, prepare, and submit the sweep. Resolves with a {@link Sweep}
     * once the platform has accepted it; the leaderboard keeps being polled in
     * the background to feed progress events and resolve
     * {@link Sweep#await()}.
     *
     * @param req  the grid, the instrument, and the window
     * @param opts tuning knobs; {@code null} takes {@link SweepOptions#defaults()}
     * @return the handle, once accepted
     */
    public CompletableFuture<Sweep> submit(SweepRequest req, SweepOptions opts) {
        Objects.requireNonNull(req, "request");
        SweepOptions safeOpts = opts != null ? opts : SweepOptions.defaults();

        return CompletableFuture.supplyAsync(() -> {
            emit(safeOpts.onProgress(), new SweepProgressEvent(BacktestStage.COMPILING, null));
            String strategyId = compileStrategy(req.strategy());

            emit(safeOpts.onProgress(), new SweepProgressEvent(BacktestStage.PREPARING, null));
            PrepareAccepted prepared = prepareData(req, safeOpts);
            String requestId = prepared.getJobId();

            emit(safeOpts.onProgress(), new SweepProgressEvent(BacktestStage.EXECUTING, null));
            ExecuteSweepAccepted accepted = ApiCalls.call(
                    () -> backtestingApi.executeSweep(
                            req.exchangeId(), req.type(), requestId, buildSweepBody(req, strategyId)),
                    "Sweep submission failed",
                    QTSExecutionError::new);
            if (accepted == null || accepted.getSweepId() == null) {
                throw new QTSExecutionError("Missing sweepId in executeSweep response");
            }
            // The handle addresses the sweep with the requestId of the dataset just prepared —
            // the value this workflow already knows — rather than the acceptance echo of it.
            return buildSweep(accepted, requestId, prepared.getCadence(), strategyId, req, safeOpts);
        }, executor);
    }

    /**
     * Compile and prepare a sweep's input, then validate the exact body used by submission.
     *
     * @param req the grid, instrument and window
     * @param opts tuning knobs, or null to use defaults
     * @return the proposed size, shards and invalid offsets
     */
    public CompletableFuture<SweepValidation> validate(SweepRequest req, SweepOptions opts) {
        Objects.requireNonNull(req, "request");
        SweepOptions safeOpts = opts != null ? opts : SweepOptions.defaults();
        return CompletableFuture.supplyAsync(() -> {
            emit(safeOpts.onProgress(), new SweepProgressEvent(BacktestStage.COMPILING, null));
            String strategyId = compileStrategy(req.strategy());
            emit(safeOpts.onProgress(), new SweepProgressEvent(BacktestStage.PREPARING, null));
            String requestId = prepareData(req, safeOpts).getJobId();
            return ApiCalls.call(
                    () -> backtestingApi.validateSweep(
                            req.exchangeId(), req.type(), requestId, buildSweepBody(req, strategyId)),
                    "Sweep validation failed", QTSExecutionError::new);
        }, executor);
    }

    /**
     * Compile and submit a sweep group over several of the caller's datasets.
     * Resolves with a {@link SweepGroup} once the platform has accepted it; the
     * leaderboard keeps being polled in the background to feed progress events
     * and resolve {@link SweepGroup#await()}.
     *
     * <p>There is no prepare stage and no {@code requestId} here: the group
     * names its datasets, and the platform prepares each of them itself when it
     * accepts the submit. The workflow is compile, then submit. The poll stops
     * on any status other than {@code RUNNING}, which is also what releases the
     * group from the account's running executions.
     *
     * @param req  the datasets, the grid, and the optional attach
     * @param opts tuning knobs; {@code null} takes {@link SweepGroupOptions#defaults()}
     * @return the handle, once accepted
     */
    public CompletableFuture<SweepGroup> submitGroup(SweepGroupRequest req, SweepGroupOptions opts) {
        Objects.requireNonNull(req, "request");
        SweepGroupOptions safeOpts = opts != null ? opts : SweepGroupOptions.defaults();

        return CompletableFuture.supplyAsync(() -> {
            emit(safeOpts.onProgress(), new SweepGroupProgressEvent(BacktestStage.COMPILING, null));
            String strategyId = compileStrategy(req.strategy());

            emit(safeOpts.onProgress(), new SweepGroupProgressEvent(BacktestStage.EXECUTING, null));
            ExecuteSweepGroupAccepted accepted = ApiCalls.call(
                    () -> backtestingApi.executeSweepGroup(req.type(), buildGroupBody(req, strategyId)),
                    "Sweep group submission failed",
                    QTSExecutionError::new);
            if (accepted == null || accepted.getGroupId() == null) {
                throw new QTSExecutionError("Missing groupId in executeSweepGroup response");
            }
            return buildGroup(accepted, strategyId, req, safeOpts);
        }, executor);
    }

    /** Read retained backtest, sweep and sweep-group history for the caller. */
    public BacktestList getBacktests(BacktestHistoryQuery query) {
        BacktestHistoryQuery filters = query == null ? BacktestHistoryQuery.defaults() : query;
        return ApiCalls.call(
                () -> backtestingApi.listBacktests(filters.kind(), filters.strategyId(), filters.limit(), filters.cursor()),
                "Backtest history request failed",
                QTSError::new);
    }

    /** Compile and check a group without submitting any sweeps. */
    public CompletableFuture<SweepGroupValidation> validateGroup(SweepGroupRequest request) {
        Objects.requireNonNull(request, "request");
        return CompletableFuture.supplyAsync(() -> {
            String strategyId = compileStrategy(request.strategy());
            return ApiCalls.call(
                    () -> backtestingApi.validateSweepGroup(request.type(), buildGroupBody(request, strategyId)),
                    "Sweep group validation failed",
                    QTSExecutionError::new);
        }, executor);
    }

    private PrepareAccepted prepareData(SweepRequest req, SweepOptions opts) {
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
                percent -> emit(opts.onProgress(), new SweepProgressEvent(BacktestStage.PREPARING, percent)),
                // A thinly covered window is about to be scored once per parameter vector, so the
                // coverage ratio is worth at least as much here as on a single backtest.
                state -> emit(opts.onProgress(), new SweepProgressEvent(
                        BacktestStage.PREPARING, 100.0, state.getCoverageRatio(), null)));
    }

    /**
     * The grid of a sweep, built in one place so that a sweep and a sweep group
     * given the same axes, sampler, seed and objective send the same grid.
     */
    private static SweepSpecRequest buildSweepSpec(
            Map<String, ParamAxis> grid, SweepSampler sampler, Integer samples, Long seed,
            SweepObjective objective) {
        Map<String, SweepAxis> params = new LinkedHashMap<>();
        grid.forEach((name, axis) -> params.put(name, axis.wire()));

        SweepSpecRequest spec = new SweepSpecRequest().params(params);
        if (sampler != null) spec.sampler(sampler.wire());
        if (samples != null) spec.samples(samples);
        if (seed != null) spec.seed(seed);
        if (objective != null) {
            spec.objective(SweepSpecRequest.ObjectiveEnum.fromValue(objective.wire()));
        }
        return spec;
    }

    private ExecuteSweepRequest buildSweepBody(SweepRequest req, String strategyId) {
        SweepSpecRequest spec = buildSweepSpec(
                req.params(), req.sampler(), req.samples(), req.seed(), req.objective());

        ExecuteSweepRequest body = new ExecuteSweepRequest()
                .strategyId(strategyId)
                .sweep(spec)
                .baseConfig(req.baseConfig())
                .offset(req.offset())
                .offsets(req.offsets())
                .attachDelay(req.attachDelay())
                // Nothing is sent when there is no notice data, as before the field existed.
                .attachContext(AttachContexts.wire(req.attachContext()));

        WalkForwardSpec wf = req.walkForward();
        if (wf != null) {
            WalkForwardRequest wfBody = new WalkForwardRequest().folds(wf.folds());
            if (wf.inSamplePct() != null) wfBody.inSamplePct(wf.inSamplePct());
            body.walkForward(wfBody);
        }
        if (req.equityCurve() != null) {
            body.equityCurve(req.equityCurve());
        }
        if (req.storeSignals() != null) {
            body.storeSignals(req.storeSignals());
        }
        return body;
    }

    private ExecuteSweepGroupRequest buildGroupBody(SweepGroupRequest req, String strategyId) {
        // The generated body starts both id lists empty, and an empty list is sent, not left out. A
        // submit that named a collection would then also carry datasetIds, and one that named
        // datasets would carry excludeDatasetIds without a collection; the platform refuses both.
        // Only the list the request actually uses goes on the wire.
        return new ExecuteSweepGroupRequest()
                .strategyId(strategyId)
                .sweep(buildSweepSpec(
                        req.params(), req.sampler(), req.samples(), req.seed(), req.objective()))
                .baseConfig(req.baseConfig())
                .equityCurve(req.equityCurve())
                .collectionId(req.collectionId())
                .excludeDatasetIds(req.excludeDatasetIds().isEmpty() ? null : req.excludeDatasetIds())
                .datasetIds(req.datasetIds().isEmpty() ? null : req.datasetIds())
                .offset(req.offset())
                .offsets(req.offsets())
                .attachDelay(req.attachDelay());
    }

    private Sweep buildSweep(
            ExecuteSweepAccepted accepted, String requestId, String cadence, String strategyId,
            SweepRequest req, SweepOptions opts) {

        String sweepId = accepted.getSweepId();
        SubmissionPublisher<SweepProgressEvent> publisher = new SubmissionPublisher<>(executor, 16);
        AtomicReference<State> state = new AtomicReference<>(State.EXECUTING);
        CompletableFuture<ExecuteSweepResult> resultFuture = new CompletableFuture<>();

        Consumer<SweepProgressEvent> progressSink = p -> {
            emit(opts.onProgress(), p);
            publisher.submit(p);
        };

        // Unlike a backtest, this does NOT cancel the polling future: a cancelled sweep keeps
        // every row it already finished, and the only way the SDK can hand those back is to keep
        // polling until the platform reports CANCELLED with no shards still in flight.
        Runnable cancelHook = () -> {
            try {
                backtestingApi.cancelSweep(req.exchangeId(), req.type(), requestId, sweepId);
            } catch (Exception ignore) {
                // Best effort
            }
        };

        CompletableFuture.supplyAsync(
                () -> pollSweep(sweepId, requestId, req, opts, progressSink),
                executor
        ).whenComplete((result, err) -> {
            try {
                if (err != null) {
                    Throwable cause = unwrap(err);
                    // An interrupted poll is a cancellation, not a failure; everything else
                    // (transport, HTTP, stage timeout) is.
                    state.set(cause instanceof QTSCanceledError ? State.CANCELED : State.FAILED);
                    resultFuture.completeExceptionally(cause);
                    publisher.closeExceptionally(cause);
                } else {
                    state.set(isCancelled(result) ? State.CANCELED : State.COMPLETED);
                    resultFuture.complete(result);
                    publisher.close();
                }
            } catch (Throwable t) {
                log.warn("Sweep finalization raised", t);
            }
        });

        return new Sweep(
                accepted, requestId, strategyId, cadence, resultFuture, publisher, state, cancelHook,
                (order, ranking, offset, rank) -> readResults(
                        req.exchangeId(), req.type(), requestId, sweepId, order, ranking, offset, rank, QTSError::new),
                (objective, offset) -> readSensitivity(
                        req.exchangeId(), req.type(), requestId, sweepId, objective, offset));
    }

    private SweepGroup buildGroup(
            ExecuteSweepGroupAccepted accepted, String strategyId,
            SweepGroupRequest req, SweepGroupOptions opts) {

        String groupId = accepted.getGroupId();
        SubmissionPublisher<SweepGroupProgressEvent> publisher = new SubmissionPublisher<>(executor, 16);
        AtomicReference<SweepGroup.State> state = new AtomicReference<>(SweepGroup.State.EXECUTING);
        CompletableFuture<ExecuteSweepGroupResult> resultFuture = new CompletableFuture<>();

        Consumer<SweepGroupProgressEvent> progressSink = p -> {
            emit(opts.onProgress(), p);
            publisher.submit(p);
        };

        // Like a sweep, this does not cancel the polling future: the platform reports CANCELLED at
        // once and keeps the datasets that had finished, and the poll is how the SDK hands those
        // back. Unlike a sweep there are no shards to drain, so CANCELLED ends the poll.
        Runnable cancelHook = () -> {
            try {
                backtestingApi.cancelSweepGroup(req.type(), groupId);
            } catch (Exception ignore) {
                // Best effort
            }
        };

        CompletableFuture.supplyAsync(
                () -> pollGroup(groupId, req, opts, progressSink),
                executor
        ).whenComplete((result, err) -> {
            try {
                if (err != null) {
                    Throwable cause = unwrap(err);
                    state.set(cause instanceof QTSCanceledError
                            ? SweepGroup.State.CANCELED : SweepGroup.State.FAILED);
                    resultFuture.completeExceptionally(cause);
                    publisher.closeExceptionally(cause);
                } else {
                    state.set(isGroupCancelled(result)
                            ? SweepGroup.State.CANCELED : SweepGroup.State.COMPLETED);
                    resultFuture.complete(result);
                    publisher.close();
                }
            } catch (Throwable t) {
                log.warn("Sweep group finalization raised", t);
            }
        });

        return new SweepGroup(
                accepted, strategyId, resultFuture, publisher, state, cancelHook,
                (rank, offset) -> readGroup(req.type(), groupId, rank, offset, QTSError::new));
    }

    private ExecuteSweepGroupResult pollGroup(
            String groupId,
            SweepGroupRequest req,
            SweepGroupOptions opts,
            Consumer<SweepGroupProgressEvent> progressSink) {

        ExecuteSweepGroupResult finalResult = Polling.poll(
                BacktestStage.EXECUTING.toString(),
                opts.pollInterval(), opts.maxPollInterval(), opts.timeout(),
                () -> readGroup(req.type(), groupId, opts.rankQuery(), null, QTSExecutionError::new),
                SweepWorkflow::groupStillRunning,
                r -> progressSink.accept(new SweepGroupProgressEvent(
                        BacktestStage.EXECUTING, groupPercentOf(r), r == null ? null : r.getProgress())));

        log.info("Sweep group {} finished: status={} vectors={} failed={}",
                groupId,
                groupStatusOf(finalResult),
                finalResult != null ? finalResult.getLeaderboardSize() : null,
                finalResult != null && finalResult.getFailed() != null ? finalResult.getFailed().size() : null);
        return finalResult;
    }

    /**
     * One read of the group's leaderboard. Both the background poll and the
     * handle's re-read go through here, so the route and the {@code rank}
     * parameter are encoded in exactly one place. The caller chooses the error
     * type, as for {@link #readResults}: a transport fault under the poll is the
     * group failing to advance, and under a re-read it is just a read that did
     * not arrive.
     */
    private ExecuteSweepGroupResult readGroup(
            DataSourceType type, String groupId, String rank, String offset,
            BiFunction<String, Throwable, ? extends QTSError> errorCtor) {
        return ApiCalls.call(
                () -> backtestingApi.getSweepGroupResult(
                        type, groupId, rank, offset),
                "Sweep group result request failed",
                errorCtor);
    }

    private ExecuteSweepResult pollSweep(
            String sweepId,
            String requestId,
            SweepRequest req,
            SweepOptions opts,
            Consumer<SweepProgressEvent> progressSink) {

        ExecuteSweepResult finalResult = Polling.poll(
                BacktestStage.EXECUTING.toString(),
                opts.pollInterval(), opts.maxPollInterval(), opts.timeout(),
                () -> readResults(req.exchangeId(), req.type(), requestId, sweepId,
                        opts.order(), opts.ranking(), null, opts.rank(), QTSExecutionError::new),
                SweepWorkflow::stillRunning,
                r -> progressSink.accept(new SweepProgressEvent(
                        BacktestStage.EXECUTING, percentOf(r), null, r == null ? null : r.getProgress())));

        log.info("Sweep {} finished: status={} rows={} ranking={} walkForward={}",
                sweepId,
                statusOf(finalResult),
                finalResult != null ? finalResult.getLeaderboardSize() : null,
                finalResult != null ? finalResult.getRanking() : null,
                finalResult != null && finalResult.getWalkForward() != null);
        return finalResult;
    }

    /**
     * One read of the sweep's leaderboard. Both the background poll and the
     * handle's re-read go through here, so the view parameters are encoded in
     * exactly one place.
     *
     * <p>The error type is the caller's to choose, and it is the one thing the
     * two paths do not share. A transport fault under the poll is the sweep a
     * caller is waiting on failing to advance, which is what
     * {@link QTSExecutionError} means; the same fault under
     * {@link Sweep#results(SweepOrder, SweepRanking)} is just a read that did
     * not arrive, and is raised as a plain {@link QTSError} — the type
     * {@link #readSensitivity} has always used for the sibling read.
     */
    private ExecuteSweepResult readResults(
            String exchangeId, DataSourceType type, String requestId, String sweepId,
            SweepOrder order, SweepRanking ranking, String offset, String rank,
            java.util.function.BiFunction<String, Throwable, ? extends QTSError> errorCtor) {
        return ApiCalls.call(
                () -> backtestingApi.getSweepResult(
                        exchangeId, type, requestId, sweepId, null,
                        order != null ? order.wire() : null,
                        ranking != null ? ranking.wire() : null, offset, rank),
                "Sweep result request failed",
                errorCtor);
    }

    private SweepSensitivity readSensitivity(
            String exchangeId, DataSourceType type, String requestId, String sweepId,
            SweepObjective objective, String offset) {
        return ApiCalls.call(
                () -> backtestingApi.getSweepSensitivity(
                        exchangeId, type, requestId, sweepId,
                        objective != null ? objective.wire() : null, offset),
                "Sweep sensitivity request failed",
                QTSError::new);
    }

    private String compileStrategy(String source) {
        String strategyId = strategyClient.compile(source);
        if (strategyId == null || strategyId.isBlank()) {
            throw new QTSStrategyCompileError("Compile response missing strategyId");
        }
        return strategyId;
    }

    /**
     * Status of a sweep snapshot, or {@code null} when the response carries
     * none. Reading it through this keeps a body-less response a poll rather
     * than a {@code NullPointerException} raised inside the retry predicate —
     * see {@code BacktestWorkflow#statusOf} for what that failure looks like.
     */
    private static ExecuteSweepResult.StatusEnum statusOf(ExecuteSweepResult result) {
        return result == null ? null : result.getStatus();
    }

    private static boolean isCancelled(ExecuteSweepResult result) {
        return statusOf(result) == ExecuteSweepResult.StatusEnum.CANCELLED;
    }

    /**
     * A cancellation is acknowledged before runs already in flight have drained.
     * Keep reading the leaderboard until the API reports no pending shards.
     */
    private static boolean stillRunning(ExecuteSweepResult result) {
        Normalized status = StatusNormalizer.normalize(statusOf(result));
        if (status == Normalized.IN_PROGRESS) return true;
        if (!isCancelled(result)) return false;
        SweepProgress progress = result.getProgress();
        return progress != null
                && progress.getPendingShards() != null
                && progress.getPendingShards() > 0;
    }

    /**
     * Percentage of the sweep's runs that have finished. Deliberately computed
     * from the run-level counts: the shard counts alongside them partition
     * units of work, not runs, and mixing the two reports a percentage of
     * neither.
     */
    private static Double percentOf(ExecuteSweepResult result) {
        if (result == null || result.getProgress() == null) return null;
        SweepProgress p = result.getProgress();
        if (p.getDone() == null || p.getTotal() == null || p.getTotal() <= 0) return null;
        return (p.getDone().doubleValue() / p.getTotal()) * 100.0;
    }

    /**
     * Status of a group snapshot, or {@code null} when the response carries
     * none, so that a body-less response is a poll and not a
     * {@code NullPointerException} inside the retry predicate (see
     * {@link #statusOf}).
     */
    private static ExecuteSweepGroupResult.StatusEnum groupStatusOf(ExecuteSweepGroupResult result) {
        return result == null ? null : result.getStatus();
    }

    private static boolean isGroupCancelled(ExecuteSweepGroupResult result) {
        return groupStatusOf(result) == ExecuteSweepGroupResult.StatusEnum.CANCELLED;
    }

    /**
     * Only {@code RUNNING} keeps the poll going. {@code COMPLETED},
     * {@code PARTIAL} and {@code CANCELLED} are all final, and a cancelled
     * group has no runs left to drain, so no further read changes the answer.
     */
    private static boolean groupStillRunning(ExecuteSweepGroupResult result) {
        return StatusNormalizer.normalize(groupStatusOf(result)) == Normalized.IN_PROGRESS;
    }

    /**
     * Percentage of the group's runs that have finished, from the run counts
     * rather than the dataset counts beside them, which measure another unit.
     */
    private static Double groupPercentOf(ExecuteSweepGroupResult result) {
        if (result == null || result.getProgress() == null) return null;
        ExecuteSweepGroupResultProgress p = result.getProgress();
        if (p.getRunsDone() == null || p.getRuns() == null || p.getRuns() <= 0) return null;
        return (p.getRunsDone().doubleValue() / p.getRuns()) * 100.0;
    }

    private static <T> void emit(Consumer<T> sink, T p) {
        if (sink == null) return;
        try {
            sink.accept(p);
        } catch (RuntimeException e) {
            log.warn("onProgress callback threw", e);
        }
    }

    private static Throwable unwrap(Throwable t) {
        if (t instanceof java.util.concurrent.CompletionException && t.getCause() != null) {
            return t.getCause();
        }
        return t;
    }
}
