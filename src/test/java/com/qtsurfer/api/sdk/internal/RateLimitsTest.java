package com.qtsurfer.api.sdk.internal;

import com.qtsurfer.api.client.invoker.ApiException;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSExecutionError;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.http.HttpHeaders;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a {@code 429} asks of a poll: how it is recognized and how long the wait is. */
class RateLimitsTest {

    private static final Duration FLOOR = Duration.ofMillis(5);

    private static QTSError failure(int status, String retryAfterName, String retryAfter, String body) {
        HttpHeaders headers = retryAfter == null
                ? HttpHeaders.of(Map.of(), (name, value) -> true)
                : HttpHeaders.of(Map.of(retryAfterName, List.of(retryAfter)), (name, value) -> true);
        return new QTSExecutionError("Sweep result request failed: HTTP " + status,
                new ApiException(status, "HTTP " + status, headers, body));
    }

    private static QTSError rateLimited(String retryAfter) {
        return failure(429, "Retry-After", retryAfter, null);
    }

    // ---- recognizing a 429 ----

    /** A gateway answers with a status, and possibly a page, a text or nothing: the status is enough. */
    @Test
    void a429IsRecognizedByItsStatusWhateverItsBody() {
        assertTrue(RateLimits.isRateLimited(failure(429, "Retry-After", null, null)));
        assertTrue(RateLimits.isRateLimited(failure(429, "Retry-After", null, "")));
        assertTrue(RateLimits.isRateLimited(failure(429, "Retry-After", null, "Too Many Requests")));
        assertTrue(RateLimits.isRateLimited(failure(429, "Retry-After", null,
                "<html><body><h1>429 Too Many Requests</h1></body></html>")));
        assertTrue(RateLimits.isRateLimited(failure(429, "Retry-After", null, "{\"error\":\"slow down\"}")));
    }

    @Test
    void a429OfThePlatformThatSaysNothingOfRetryingIsWaitedOut() {
        assertTrue(RateLimits.isRateLimited(failure(429, "Retry-After", null,
                "{\"code\":429,\"message\":\"Too many active backtests. Wait for some to complete.\"}")));
        assertTrue(RateLimits.isRateLimited(failure(429, "Retry-After", "3",
                "{\"code\":429,\"message\":\"At capacity\",\"retryable\":true}")));
    }

    /** A limit of the account's plan is the one 429 that waiting does not clear, and the body says so. */
    @Test
    void a429TheBodyMarksAsNotRetryableIsNotWaitedOut() {
        assertFalse(RateLimits.isRateLimited(failure(429, "Retry-After", null,
                "{\"code\":429,\"message\":\"Your plan allows 3 collections\","
                        + "\"reason\":\"PLAN_LIMIT\",\"retryable\":false}")));
    }

    @Test
    void anythingButA429IsNotRateLimited() {
        assertFalse(RateLimits.isRateLimited(failure(500, "Retry-After", "1", null)));
        assertFalse(RateLimits.isRateLimited(failure(503, "Retry-After", "1", null)));
        assertFalse(RateLimits.isRateLimited(failure(404, "Retry-After", null, null)));
        assertFalse(RateLimits.isRateLimited(failure(402, "Retry-After", null, null)));
        assertFalse(RateLimits.isRateLimited(new QTSExecutionError("not an http failure")));
        assertFalse(RateLimits.isRateLimited(new QTSExecutionError("transport", new IOException("reset"))));
    }

    // ---- the wait the SDK picks ----

    @Test
    void theWaitWithoutARetryAfterDoublesFromOneSecondToThirty() {
        long[] expected = {1, 2, 4, 8, 16, 30, 30, 30};
        for (int consecutive = 0; consecutive < expected.length; consecutive++) {
            assertEquals(Duration.ofSeconds(expected[consecutive]),
                    RateLimits.waitBeforeRetry(rateLimited(null), consecutive, FLOOR),
                    "after " + consecutive + " earlier 429s in a row");
        }
    }

    @Test
    void theOwnWaitStaysAtTheCapHoweverLongTheRun() {
        assertEquals(RateLimits.MAX_WAIT, RateLimits.ownWait(1_000));
        assertEquals(RateLimits.MAX_WAIT, RateLimits.ownWait(Integer.MAX_VALUE));
        assertEquals(RateLimits.INITIAL_WAIT, RateLimits.ownWait(-5));
    }

    // ---- the wait the response asks for ----

    @Test
    void aRetryAfterInSecondsIsRespectedWhateverTheRunOf429s() {
        assertEquals(Duration.ofSeconds(7), RateLimits.waitBeforeRetry(rateLimited("7"), 0, FLOOR));
        assertEquals(Duration.ofSeconds(7), RateLimits.waitBeforeRetry(rateLimited("7"), 9, FLOOR));
        // It may be longer than the SDK's own cap: the platform knows better.
        assertEquals(Duration.ofSeconds(120), RateLimits.waitBeforeRetry(rateLimited("120"), 0, FLOOR));
    }

    @Test
    void theHeaderNameIsMatchedWithoutRegardToCase() {
        assertEquals(Duration.ofSeconds(4),
                RateLimits.waitBeforeRetry(failure(429, "retry-after", "4", null), 0, FLOOR));
        assertEquals(Duration.ofSeconds(4),
                RateLimits.waitBeforeRetry(failure(429, "RETRY-AFTER", " 4 ", null), 0, FLOOR));
    }

    /** {@code Retry-After: 0} asks to try again at once; the poll's own interval keeps that from being a tight loop. */
    @Test
    void aRetryAfterOfZeroGivesTheNextRegularPollNotATightLoop() {
        assertEquals(Duration.ofMillis(500),
                RateLimits.waitBeforeRetry(rateLimited("0"), 0, Duration.ofMillis(500)));
        assertEquals(FLOOR, RateLimits.waitBeforeRetry(rateLimited("0"), 3, FLOOR));
        assertEquals(Duration.ofSeconds(2),
                RateLimits.waitBeforeRetry(rateLimited("2"), 0, Duration.ofMillis(500)));
    }

    /** What a header cannot be read as is no hint at all: the SDK's own wait applies. */
    @Test
    void aRetryAfterThatIsNotAWholeNumberOfSecondsIsIgnored() {
        for (String unreadable : List.of("Wed, 21 Oct 2026 07:28:00 GMT", "soon", "-3", "1.5", "99999999999999999999")) {
            QTSError error = rateLimited(unreadable);
            assertTrue(RateLimits.retryAfter(error).isEmpty(), "readable: '" + unreadable + "'");
            assertEquals(Duration.ofSeconds(4), RateLimits.waitBeforeRetry(error, 2, FLOOR),
                    "for '" + unreadable + "'");
        }
        assertTrue(RateLimits.retryAfter(rateLimited(null)).isEmpty());
    }

    @Test
    void anAbsurdRetryAfterIsCutToOneHour() {
        assertEquals(RateLimits.MAX_RETRY_AFTER,
                RateLimits.waitBeforeRetry(rateLimited("86400"), 0, FLOOR));
        assertEquals(RateLimits.MAX_RETRY_AFTER,
                RateLimits.waitBeforeRetry(rateLimited(String.valueOf(Long.MAX_VALUE)), 0, FLOOR));
    }
}
