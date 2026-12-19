package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.ExecuteSweepGroupResultProgress;

/**
 * Emitted at stage transitions and after each poll of a running sweep group.
 *
 * <p>A group has two stages, {@link BacktestStage#COMPILING} and {@link BacktestStage#EXECUTING}.
 * It never reports {@link BacktestStage#PREPARING}: nothing is prepared beforehand, and the
 * platform prepares each dataset itself once it accepts the submit.
 *
 * <p>The {@code snapshot} counts in two units, and they are not interchangeable:
 * {@link ExecuteSweepGroupResultProgress#getDatasetsDone()} counts the datasets whose sweep has
 * ended, however it ended, out of {@link ExecuteSweepGroupResultProgress#getDatasets()}, while
 * {@link ExecuteSweepGroupResultProgress#getRunsDone()} counts finished runs out of
 * {@link ExecuteSweepGroupResultProgress#getRuns()}, the runs of the whole group. The leaderboard
 * of a running group counts only the datasets that have ended.
 *
 * @param stage    current workflow stage
 * @param percent  0-100, computed from the runs finished out of the runs of the whole group.
 *                 {@code null} on stage transitions before the first poll, and when the platform
 *                 reports no runs yet
 * @param snapshot the platform's progress record for the group. Non-{@code null} only on
 *                 {@link BacktestStage#EXECUTING} events that follow a poll
 */
public record SweepGroupProgressEvent(
        BacktestStage stage,
        Double percent,
        ExecuteSweepGroupResultProgress snapshot) {

    /**
     * Convenience form for stage transitions; {@code snapshot} defaults to {@code null}.
     *
     * @param stage   current workflow stage
     * @param percent 0-100, or {@code null}
     */
    public SweepGroupProgressEvent(BacktestStage stage, Double percent) {
        this(stage, percent, null);
    }
}
