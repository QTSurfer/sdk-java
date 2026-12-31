package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.ExecuteSweepGroupAccepted;
import com.qtsurfer.api.client.model.ExecuteSweepGroupResult;
import com.qtsurfer.api.client.model.SweepGroupDataset;
import com.qtsurfer.api.client.model.SweepGroupVector;
import com.qtsurfer.api.sdk.errors.QTSError;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Handle for a running sweep group. Returned by
 * {@link QTSurfer#executeSweepGroup(SweepGroupRequest)} once the platform has accepted the group;
 * the leaderboard keeps being polled in the background.
 *
 * <ul>
 *   <li>{@link #await()} resolves with the final {@link ExecuteSweepGroupResult}.</li>
 *   <li>{@link #getResult(SweepGroupRank)} re-reads the group in another order without re-running
 *       anything.</li>
 *   <li>{@link #getProgress()} streams {@link SweepGroupProgressEvent}s.</li>
 *   <li>{@link #cancel()} cancels the group and the sweep of every dataset in it.</li>
 *   <li>{@link #getState()} returns a local snapshot of the lifecycle.</li>
 *   <li>{@link #getAccepted()} carries what acceptance already answered: the datasets the group
 *       froze, the effective seed, the grid size and whether this submit created anything.</li>
 * </ul>
 *
 * <p>Each frozen dataset carries the {@code requestId} and {@code sweepId} of its own ordinary
 * sweep, which is how to read that dataset's leaderboard, plateau scores and retained curves with
 * the sweep routes of the platform's API. The {@code gridIx} of a leaderboard entry is the
 * {@code runIx} of that vector in the sweep of each dataset.
 */
public final class SweepGroup {

    /** Sweep group lifecycle as observed by the SDK. */
    public enum State {
        /** Submitted and being polled. */
        EXECUTING,
        /** Finished. The platform's own status may still be {@code PARTIAL}. */
        COMPLETED,
        /** The poll itself failed: transport, HTTP, or a stage timeout. */
        FAILED,
        /** The platform reported the group as cancelled. */
        CANCELED
    }

    private final ExecuteSweepGroupAccepted accepted;
    private final String strategyId;
    private final CompletableFuture<ExecuteSweepGroupResult> result;
    private final Flow.Publisher<SweepGroupProgressEvent> progress;
    private final AtomicReference<State> state;
    private final Runnable cancelHook;
    private final BiFunction<String, String, ExecuteSweepGroupResult> resultReader;
    private final Function<SweepGroupRank, ExecuteSweepGroupResult> legacyResultReader;

    /**
     * Internal constructor used by the SDK workflow; not part of the public contract.
     *
     * @param accepted     the platform's acceptance of the group, exactly as it answered
     * @param strategyId   the compilation every trial runs
     * @param result       resolves with the final leaderboard
     * @param progress     feed of progress events
     * @param state        lifecycle holder, shared with the polling task
     * @param cancelHook   requests server-side cancellation
     * @param resultReader re-reads the leaderboard for an optional order
     */
    public SweepGroup(
            ExecuteSweepGroupAccepted accepted,
            String strategyId,
            CompletableFuture<ExecuteSweepGroupResult> result,
            Flow.Publisher<SweepGroupProgressEvent> progress,
            AtomicReference<State> state,
            Runnable cancelHook,
            Function<SweepGroupRank, ExecuteSweepGroupResult> resultReader) {
        this(accepted, strategyId, result, progress, state, cancelHook, null, resultReader);
    }

    /** Internal constructor that supports composite rankings and offset views. */
    public SweepGroup(ExecuteSweepGroupAccepted accepted, String strategyId,
                      CompletableFuture<ExecuteSweepGroupResult> result, Flow.Publisher<SweepGroupProgressEvent> progress,
                      AtomicReference<State> state, Runnable cancelHook,
                      BiFunction<String, String, ExecuteSweepGroupResult> resultReader) {
        this(accepted, strategyId, result, progress, state, cancelHook, resultReader, null);
    }

    private SweepGroup(ExecuteSweepGroupAccepted accepted, String strategyId,
                       CompletableFuture<ExecuteSweepGroupResult> result, Flow.Publisher<SweepGroupProgressEvent> progress,
                       AtomicReference<State> state, Runnable cancelHook,
                       BiFunction<String, String, ExecuteSweepGroupResult> resultReader,
                       Function<SweepGroupRank, ExecuteSweepGroupResult> legacyResultReader) {
        this.accepted = Objects.requireNonNull(accepted, "accepted");
        this.strategyId = Objects.requireNonNull(strategyId, "strategyId");
        this.result = Objects.requireNonNull(result, "result");
        this.progress = Objects.requireNonNull(progress, "progress");
        this.state = Objects.requireNonNull(state, "state");
        this.cancelHook = Objects.requireNonNull(cancelHook, "cancelHook");
        this.resultReader = resultReader;
        this.legacyResultReader = legacyResultReader;
    }

    /**
     * Server-side groupId, which names the group in the routes that read and cancel it.
     *
     * @return the group identifier
     */
    public String getId() { return accepted.getGroupId(); }

    /**
     * The compiled strategy every trial of every dataset shares.
     *
     * @return the strategyId
     */
    public String getStrategyId() { return strategyId; }

    /**
     * What acceptance already answered, before a single run has finished, exactly as the platform
     * sent it:
     *
     * <ul>
     *   <li>{@link ExecuteSweepGroupAccepted#getDatasets()} is the frozen list of
     *       {@link SweepGroupDataset}s: for each, the version it will read, its span, and the
     *       {@code requestId} and {@code sweepId} of its own sweep. The list is in ascending order
     *       of {@code datasetId}, and it is what the figures cover: a dataset added to the
     *       collection later is not in the group.</li>
     *   <li>{@link ExecuteSweepGroupAccepted#getSeed()} is the effective seed, generated
     *       platform-side when the request omitted one. Submitting it again repeats the group.</li>
     *   <li>{@link ExecuteSweepGroupAccepted#getQueued()} is {@code false} when an identical group
     *       already existed and nothing new was created. The handle is still valid and still
     *       resolves; it reads a group this call did not start.</li>
     *   <li>{@link ExecuteSweepGroupAccepted#getGridSize()} and
     *       {@link ExecuteSweepGroupAccepted#getTotalRuns()} are the vectors of the grid, the same
     *       in every dataset, and the runs of the whole group.</li>
     * </ul>
     *
     * @return the acceptance record
     */
    public ExecuteSweepGroupAccepted getAccepted() { return accepted; }

    /**
     * Local snapshot of the group lifecycle; does not itself contact the server.
     *
     * @return the current state
     */
    public State getState() { return state.get(); }

    /**
     * Reactive-streams feed of progress events; terminates when the group reaches a terminal state.
     *
     * @return the progress publisher
     */
    public Flow.Publisher<SweepGroupProgressEvent> getProgress() { return progress; }

    /**
     * Resolves with the final leaderboard once the group is no longer {@code RUNNING}.
     *
     * <p><strong>This resolves on every terminal status</strong>: {@code COMPLETED},
     * {@code PARTIAL} and {@code CANCELLED} all hand back the result rather than raising, as
     * {@link Sweep#await()} does. Read {@link ExecuteSweepGroupResult#getStatus()} to find out which
     * of the three you got. The future completes exceptionally only for transport failures, HTTP
     * errors, and a stage timeout.
     *
     * <ul>
     *   <li>{@code COMPLETED}: every dataset's sweep completed.</li>
     *   <li>{@code PARTIAL}: every dataset's sweep has ended and at least one did not complete.
     *       {@link ExecuteSweepGroupResult#getFailed()} names each of those datasets with its
     *       reason, and the leaderboard still counts the results they produced. A vector a dataset
     *       did not reach has one dataset fewer.</li>
     *   <li>{@code CANCELLED}: the group was cancelled. The platform reports it at once, so unlike
     *       {@link Sweep#cancel()} there is no wait for runs to drain; the datasets whose sweep had
     *       already finished stay in the leaderboard, and the ones cut short add nothing to it.</li>
     * </ul>
     *
     * <p><strong>Only {@code RUNNING} is retried.</strong> While the group runs, the leaderboard
     * counts only the datasets whose sweep has ended, so it is partial and its order can change as
     * the rest arrive; only the result this future resolves with covers the whole group.
     *
     * <p><strong>Reading a group through to the end is what releases it.</strong> A group counts as
     * one of the account's running executions, however many datasets it holds, until a read shows
     * that it has ended or it is cancelled. Keep this poll running, or call {@link #cancel()},
     * rather than abandoning a handle.
     *
     * <h4>Reading the leaderboard</h4>
     *
     * <p>Each {@link SweepGroupVector} is one parameter vector scored across the datasets that have
     * a result for it. {@code entries} counts the datasets where it <em>entered</em>: it closed at
     * least one trade and its run did not abort. {@code wins} counts the entries that gained, and
     * {@code totalPnlPct} sums {@code pnlPct} over the entries only, not compounded.
     *
     * <p><strong>{@code winRate} and {@code profitRatio} are absent, not zero, when they have no
     * value.</strong> {@code winRate} is absent when the vector has no entries ({@code entries} is
     * {@code 0}); {@code profitRatio} is absent when it has none and when no entry lost, which still
     * ranks as the best. {@code entries} tells the two apart. No field of an entry is ever
     * {@code null} on the wire, so the generated getters return {@code null} for an absent figure.
     *
     * <p>Every {@code byDataset} cell says whether it counts: {@code entered} is {@code true} when
     * the run did not abort and closed at least one trade. With {@code entered} {@code false} the
     * cell's {@code pnlPct} and {@code pnl} are not a gain or a loss of the vector: it did not trade
     * on that dataset, or its run aborted. {@code pnl} is in the currency of each dataset's
     * instrument and cannot be added across datasets; {@code pnlPct} can.
     *
     * <p><strong>The default view is capped.</strong> When
     * {@link ExecuteSweepGroupResult#getTruncated()} is {@code true} the leaderboard shows fewer
     * vectors than {@link ExecuteSweepGroupResult#getLeaderboardSize()}; every row of a dataset is
     * in that dataset's own sweep, read with {@code order=natural}.
     *
     * @return the final leaderboard
     */
    public CompletableFuture<ExecuteSweepGroupResult> await() { return result; }

    /**
     * Re-read this group's leaderboard in the platform's default order.
     *
     * <p>Equivalent to {@link #getResult(SweepGroupRank)} with no order preference.
     *
     * @return the leaderboard as it stands now
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public ExecuteSweepGroupResult getResult() {
        return getResult(null);
    }

    /**
     * Re-read this group's leaderboard in another order, without re-running anything.
     *
     * <p>This is a read of the same group, addressed by the id this handle already holds. It does
     * not compile and does not submit, and the order is a query parameter on the read, not a
     * property of the run. {@link #await()} resolves once, in the order {@link SweepGroupOptions}
     * fixed at submit time; this is how to look at the same vectors another way afterwards.
     *
     * <p>Works on a group still in flight, where the leaderboard counts only the datasets whose
     * sweep has ended; it does not wait for the group to finish.
     *
     * <p>Synchronous: blocks the calling thread for one HTTP round trip. Like every handle-scoped
     * call, it does not take part in an {@link com.qtsurfer.api.sdk.auth.AuthenticatedClient}'s
     * refresh-on-401 policy.
     *
     * @param rank the order of the leaderboard; {@code null} takes the platform default
     *             ({@link SweepGroupRank#WIN_RATE})
     * @return the leaderboard as it stands now, in the requested order
     * @throws QTSError on HTTP 4xx/5xx or transport failure
     */
    public ExecuteSweepGroupResult getResult(SweepGroupRank rank) {
        if (legacyResultReader != null) return legacyResultReader.apply(rank);
        return getResult(rank == null ? null : rank.wire(), null);
    }

    /**
     * Read a composite leaderboard, optionally restricting it to one attachment offset.
     *
     * @param rank comma-separated metrics, highest priority first, or null for default ordering
     * @param offset one of the group's submitted offsets, or null to include all offsets
     * @return the current leaderboard
     */
    public ExecuteSweepGroupResult getResult(String rank, String offset) {
        if (resultReader == null) {
            throw new UnsupportedOperationException("This handle does not support composite leaderboard reads");
        }
        return resultReader.apply(rank, offset);
    }

    /**
     * Cancel the group and the sweep of every dataset in it.
     *
     * <p>The platform reports the group as {@code CANCELLED} at once, and the poll then resolves
     * {@link #await()} with the leaderboard of the datasets that had finished. Cancelling is a
     * request, not a stop: runs already in flight keep going until they finish, but they add
     * nothing to the leaderboard. The request is best effort: a failure to reach the platform is
     * not raised, and the poll then keeps reading until the group ends.
     *
     * <p>A cancel that arrives after the last dataset has finished changes nothing: the group
     * completes and {@link #getState()} settles on {@link State#COMPLETED}.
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

    /**
     * Compact debug representation including the group id and current state.
     *
     * @return a short description of this handle
     */
    @Override
    public String toString() {
        return "SweepGroup[" + getId() + ", state=" + state.get() + "]";
    }
}
