package com.qtsurfer.api.sdk.internal;

import com.qtsurfer.api.sdk.errors.QTSError;

import java.time.Duration;
import java.util.Optional;

/**
 * What an HTTP {@code 429} means to a poll: the platform, or a gateway in front of it, asked for
 * fewer requests. The state being polled has not changed and nothing is wrong with the job, so the
 * answer is to wait and read again, not to end the flow.
 *
 * <p>Only a read that is part of a poll is treated this way. A {@code 429} on a submission is the
 * platform refusing new work, which a caller has to hear about, and nothing here is applied to it.
 *
 * <p>The response may come from a gateway that sends neither a {@code Retry-After} header nor a JSON
 * body, so a {@code 429} is recognized by its status alone.
 */
public final class RateLimits {

    /** The wait after the first {@code 429} of a read, when the response names none. */
    public static final Duration INITIAL_WAIT = Duration.ofSeconds(1);

    /** The longest wait this SDK picks for itself; each {@code 429} in a row doubles the wait up to it. */
    public static final Duration MAX_WAIT = Duration.ofSeconds(30);

    /**
     * The longest wait taken from a {@code Retry-After} header. A value above it is cut to it, which
     * keeps an absurd header from parking a poll for days.
     */
    public static final Duration MAX_RETRY_AFTER = Duration.ofHours(1);

    private static final int MAX_DOUBLINGS = 16;

    private RateLimits() {}

    /**
     * Whether {@code error} is a {@code 429} that is worth waiting out.
     *
     * <p>It is, unless the platform's own error body says outright that sending the request again
     * will not help ({@code retryable} is {@code false}, as for a limit of the account's plan). A
     * response with no body, or a body that is not the platform's error shape, is waited out.
     *
     * @param error what the read raised
     * @return {@code true} when the read should be repeated after a wait
     */
    public static boolean isRateLimited(QTSError error) {
        if (error.getStatusCode().orElse(0) != 429) {
            return false;
        }
        boolean refusedForGood = error.getRetryable().map(retryable -> !retryable).orElse(false);
        return !refusedForGood;
    }

    /**
     * The {@code Retry-After} of the response, in whole seconds.
     *
     * @param error what the read raised
     * @return the wait asked for, cut to {@link #MAX_RETRY_AFTER}; empty when the header is absent,
     *         is negative, or is not a number of seconds (a date, for instance)
     */
    public static Optional<Duration> retryAfter(QTSError error) {
        return error.getResponseHeaders()
                .flatMap(headers -> headers.firstValue("Retry-After"))
                .flatMap(RateLimits::seconds);
    }

    /**
     * How long to wait before reading again after a {@code 429}.
     *
     * <p>A readable {@code Retry-After} is respected as the least to wait, and is never taken as
     * shorter than {@code floor}, so a {@code Retry-After: 0} gives the next regular poll and not a
     * loop of requests. Without one the wait is {@link #INITIAL_WAIT} and doubles with every
     * {@code 429} in a row, up to {@link #MAX_WAIT}: 1 s, 2 s, 4 s, 8 s, 16 s, 30 s, 30 s.
     *
     * @param error       what the read raised
     * @param consecutive how many {@code 429}s this read has already had before this one, from zero
     * @param floor       the shortest wait after a {@code Retry-After}; the poll interval
     * @return the wait
     */
    public static Duration waitBeforeRetry(QTSError error, int consecutive, Duration floor) {
        Optional<Duration> asked = retryAfter(error);
        if (asked.isPresent()) {
            return asked.get().compareTo(floor) < 0 ? floor : asked.get();
        }
        return ownWait(consecutive);
    }

    /**
     * The wait the SDK chooses when the response names none.
     *
     * @param consecutive how many {@code 429}s came before this one in a row, from zero
     * @return {@link #INITIAL_WAIT} doubled once per earlier {@code 429}, up to {@link #MAX_WAIT}
     */
    static Duration ownWait(int consecutive) {
        int doublings = Math.min(Math.max(consecutive, 0), MAX_DOUBLINGS);
        Duration wait = INITIAL_WAIT.multipliedBy(1L << doublings);
        return wait.compareTo(MAX_WAIT) > 0 ? MAX_WAIT : wait;
    }

    private static Optional<Duration> seconds(String value) {
        long seconds;
        try {
            seconds = Long.parseLong(value.strip());
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        if (seconds < 0) {
            return Optional.empty();
        }
        return Optional.of(seconds >= MAX_RETRY_AFTER.toSeconds() ? MAX_RETRY_AFTER : Duration.ofSeconds(seconds));
    }
}
