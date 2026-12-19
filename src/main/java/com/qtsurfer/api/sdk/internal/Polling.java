package com.qtsurfer.api.sdk.internal;

import dev.failsafe.FailsafeExecutor;
import dev.failsafe.TimeoutExceededException;
import com.qtsurfer.api.sdk.errors.QTSCanceledError;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSTimeoutError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The single polling loop every workflow stage runs on, on top of
 * {@link Policies#stagePoller}: interrupt handling, the per-attempt callback,
 * the wait after a {@code 429}, and the mapping from Failsafe's failures onto
 * the SDK error hierarchy.
 *
 * <p>Deliberately knows nothing about the generated models — a stage supplies
 * its own fetch, its own "keep going" predicate and its own per-attempt
 * callback, so adding a stage never widens this class.
 */
public final class Polling {

    private static final Logger log = LoggerFactory.getLogger(Polling.class);

    private Polling() {}

    /**
     * Poll {@code fetch} until {@code retryWhile} stops matching, then return
     * the last result.
     *
     * <p>A read that fails with HTTP {@code 429} is not a failed poll: the
     * platform asked for fewer requests, so the read is repeated after a wait
     * ({@link RateLimits}), as many times as it takes. The wait never outlasts
     * {@code timeout}, which still bounds the whole stage, and an interrupt of
     * the polling thread ends it. A {@code 429} the platform marks as not
     * retryable is an ordinary failure.
     *
     * @param stage           label used in the timeout message, e.g. {@code PREPARING}
     * @param pollInterval    initial interval between attempts; also the shortest wait after a
     *                        {@code Retry-After} header
     * @param maxPollInterval upper bound of the exponential backoff
     * @param timeout         overall deadline for this stage; {@code null} disables
     * @param fetch           reads the current state
     * @param retryWhile      {@code true} while the state is not terminal
     * @param onResult        called with every attempt's result, terminal or not; may be {@code null}
     * @param <T>             polled state type
     * @return the first result {@code retryWhile} rejected
     * @throws QTSTimeoutError  when the stage outlives {@code timeout}, or when the wait a
     *                          {@code 429} calls for would
     * @throws QTSCanceledError when the polling thread is interrupted
     * @throws QTSError         when {@code fetch} fails; the original error is rethrown unchanged
     *                          if it already is a {@code QTSError}
     */
    public static <T> T poll(
            String stage,
            Duration pollInterval,
            Duration maxPollInterval,
            Duration timeout,
            Supplier<T> fetch,
            Predicate<T> retryWhile,
            Consumer<T> onResult) {

        FailsafeExecutor<T> failsafe =
                Policies.stagePoller(pollInterval, maxPollInterval, timeout, retryWhile);
        long startedAt = System.nanoTime();

        Supplier<T> wrapped = () -> {
            if (Thread.currentThread().isInterrupted()) {
                throw new QTSCanceledError("Workflow aborted");
            }
            T result = fetchWaitingOutRateLimits(stage, pollInterval, timeout, startedAt, fetch);
            if (onResult != null) {
                onResult.accept(result);
            }
            return result;
        };

        try {
            return failsafe.get(wrapped::get);
        } catch (TimeoutExceededException ex) {
            throw new QTSTimeoutError("Stage " + stage + " exceeded " + timeout, ex);
        } catch (CancellationException | dev.failsafe.FailsafeException ex) {
            if (Thread.currentThread().isInterrupted()) {
                throw new QTSCanceledError("Workflow aborted", ex);
            }
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            if (cause instanceof QTSError qts) throw qts;
            throw new QTSError("Poll failed: " + cause.getMessage(), cause);
        }
    }

    /**
     * One read of the polled state, repeated after each HTTP {@code 429} until it answers or
     * something else ends it. Any other failure is raised as it came.
     */
    private static <T> T fetchWaitingOutRateLimits(
            String stage,
            Duration pollInterval,
            Duration timeout,
            long startedAt,
            Supplier<T> fetch) {

        int rateLimited = 0;
        while (true) {
            try {
                return fetch.get();
            } catch (QTSError error) {
                if (!RateLimits.isRateLimited(error)) {
                    throw error;
                }
                Duration delay = RateLimits.waitBeforeRetry(error, rateLimited, pollInterval);
                rateLimited++;
                log.info("Stage {} was rate limited (HTTP 429); reading again in {}", stage, delay);
                pause(stage, delay, timeout, startedAt, error);
            }
        }
    }

    /**
     * Sleep for {@code delay}, unless that would outlast the stage's {@code timeout}, which is
     * then reached at once rather than at its edge: the read it was waiting for could not have
     * happened within it.
     */
    private static void pause(
            String stage, Duration delay, Duration timeout, long startedAt, QTSError rateLimited) {

        if (timeout != null) {
            Duration remaining = timeout.minus(Duration.ofNanos(System.nanoTime() - startedAt));
            if (delay.compareTo(remaining) >= 0) {
                throw new QTSTimeoutError(
                        "Stage " + stage + " exceeded " + timeout
                                + " while rate limited (HTTP 429); the next read was " + delay + " away",
                        rateLimited);
            }
        }
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new QTSCanceledError("Workflow aborted", e);
        }
    }

    /**
     * Completion percentage, or {@code null} when the job does not expose
     * enough size information to compute one.
     *
     * @param size      total units of work
     * @param completed units finished so far
     * @return 0-100, or {@code null}
     */
    public static Double percent(Integer size, Integer completed) {
        if (size == null || completed == null || size <= 0) return null;
        return (completed.doubleValue() / size) * 100.0;
    }
}
