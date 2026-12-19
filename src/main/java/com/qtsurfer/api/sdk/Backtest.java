package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.ResultMap;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Handle for a running backtest execution. Returned by {@link Strategy#backtest}
 * once the execute request has been accepted by the backend.
 *
 * <ul>
 *   <li>{@link #await()} resolves with the final {@link ResultMap} when polling completes.</li>
 *   <li>{@link #progress()} streams {@link BacktestProgress} events through a {@link Flow.Publisher}.</li>
 *   <li>{@link #cancel()} triggers a best-effort server-side {@code cancelExecution}.</li>
 *   <li>{@link #state()} returns a local snapshot of the lifecycle.</li>
 *   <li>{@link #cadence()} says the cadence the data was prepared at, which the run read.</li>
 * </ul>
 */
public final class Backtest {

    /** Execution lifecycle as observed by the SDK. */
    public enum State { EXECUTING, COMPLETED, FAILED, CANCELED }

    private final String id;
    private final String cadence;
    private final Strategy strategy;
    private final CompletableFuture<ResultMap> result;
    private final Flow.Publisher<BacktestProgress> progress;
    private final AtomicReference<State> state;
    private final Runnable cancelHook;

    /** Internal constructor used by the SDK workflow; not part of the public contract. */
    public Backtest(
            String id,
            Strategy strategy,
            CompletableFuture<ResultMap> result,
            Flow.Publisher<BacktestProgress> progress,
            AtomicReference<State> state,
            Runnable cancelHook) {
        this(id, null, strategy, result, progress, state, cancelHook);
    }

    /**
     * Internal constructor used by the SDK workflow; not part of the public contract.
     *
     * @param id         the execute jobId
     * @param cadence    the cadence the data was prepared at, as the prepare reported it; may be
     *                   {@code null} when it did not say
     * @param strategy   the compiled strategy the run uses
     * @param result     resolves with the final result
     * @param progress   feed of progress events
     * @param state      lifecycle holder, shared with the polling task
     * @param cancelHook requests server-side cancellation
     */
    public Backtest(
            String id,
            String cadence,
            Strategy strategy,
            CompletableFuture<ResultMap> result,
            Flow.Publisher<BacktestProgress> progress,
            AtomicReference<State> state,
            Runnable cancelHook) {
        this.id = Objects.requireNonNull(id, "id");
        this.cadence = cadence;
        this.strategy = Objects.requireNonNull(strategy, "strategy");
        this.result = Objects.requireNonNull(result, "result");
        this.progress = Objects.requireNonNull(progress, "progress");
        this.state = Objects.requireNonNull(state, "state");
        this.cancelHook = Objects.requireNonNull(cancelHook, "cancelHook");
    }

    /** Server-side execute jobId. */
    public String id() { return id; }

    /**
     * The cadence the run reads, as the prepare reported it: the one the request named, or, when it
     * named none, the default of the account's plan (the dataset's own cadence for a user dataset).
     * Read it here rather than assuming the default, which depends on the plan.
     *
     * @return the cadence label, such as {@code "3m"}; {@code null} when the platform did not report
     *         one
     */
    public String cadence() { return cadence; }

    /** The {@link Strategy} this backtest was run against. */
    public Strategy strategy() { return strategy; }

    /** Local snapshot of the execution lifecycle; does not itself contact the server. */
    public State state() { return state.get(); }

    /** Reactive-streams feed of progress events; terminates when the job reaches a terminal state. */
    public Flow.Publisher<BacktestProgress> progress() { return progress; }

    /** Resolves with the final ResultMap. Completes exceptionally on failure or cancellation. */
    public CompletableFuture<ResultMap> await() { return result; }

    /**
     * Request cancellation. Cancels the underlying polling future and best-effort
     * calls {@code cancelExecution} server-side.
     *
     * @return {@code true} if the call caused a transition from {@link State#EXECUTING}
     */
    public boolean cancel() {
        if (!state.compareAndSet(State.EXECUTING, State.CANCELED)) {
            return false;
        }
        cancelHook.run();
        return true;
    }

    /** Compact debug representation including the job id and current state. */
    @Override
    public String toString() {
        return "Backtest[" + id + ", state=" + state.get() + "]";
    }
}
