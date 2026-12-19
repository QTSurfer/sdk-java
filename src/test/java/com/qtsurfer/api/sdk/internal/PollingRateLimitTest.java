package com.qtsurfer.api.sdk.internal;

import com.qtsurfer.api.client.invoker.ApiException;
import com.qtsurfer.api.sdk.errors.QTSCanceledError;
import com.qtsurfer.api.sdk.errors.QTSError;
import com.qtsurfer.api.sdk.errors.QTSExecutionError;
import com.qtsurfer.api.sdk.errors.QTSTimeoutError;
import org.junit.jupiter.api.Test;

import java.net.http.HttpHeaders;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the polling loop treats a read that fails with HTTP {@code 429}. */
class PollingRateLimitTest {

    private static final Duration POLL = Duration.ofMillis(5);
    private static final Duration MAX_POLL = Duration.ofMillis(10);

    private static QTSError failure(int status, String retryAfter, String body) {
        HttpHeaders headers = retryAfter == null
                ? HttpHeaders.of(Map.of(), (name, value) -> true)
                : HttpHeaders.of(Map.of("Retry-After", List.of(retryAfter)), (name, value) -> true);
        return new QTSExecutionError("Sweep result request failed: HTTP " + status,
                new ApiException(status, "HTTP " + status, headers, body));
    }

    private static String poll(Duration timeout, Supplier<String> fetch) {
        return Polling.poll("EXECUTING", POLL, MAX_POLL, timeout, fetch, state -> state.equals("RUNNING"), null);
    }

    /** The reads that were refused are repeated, and the poll then goes on as if they had not happened. */
    @Test
    void aRateLimitedReadIsRepeatedAndThePollGoesOn() {
        AtomicInteger reads = new AtomicInteger();

        String last = poll(null, () -> switch (reads.incrementAndGet()) {
            case 1, 2 -> throw failure(429, "0", null);
            case 3 -> "RUNNING";
            case 4 -> throw failure(429, "0", "Too Many Requests");
            default -> "DONE";
        });

        assertEquals("DONE", last);
        assertEquals(5, reads.get());
    }

    @Test
    void theProgressCallbackHearsOnlyTheReadsThatAnswered() {
        AtomicInteger reads = new AtomicInteger();
        AtomicInteger heard = new AtomicInteger();

        Polling.poll("EXECUTING", POLL, MAX_POLL, null,
                () -> {
                    if (reads.incrementAndGet() <= 2) throw failure(429, "0", null);
                    return "DONE";
                },
                state -> state.equals("RUNNING"),
                state -> heard.incrementAndGet());

        assertEquals(3, reads.get());
        assertEquals(1, heard.get());
    }

    @Test
    void anyOtherFailureStillEndsThePoll() {
        AtomicInteger reads = new AtomicInteger();
        QTSError server = failure(500, null, "{\"code\":500,\"message\":\"boom\"}");

        QTSError thrown = assertThrows(QTSError.class, () -> poll(null, () -> {
            reads.incrementAndGet();
            throw server;
        }));

        assertSame(server, thrown);
        assertEquals(1, reads.get());
    }

    /** The platform says retrying will not help, as for a limit of the plan: waiting would never end. */
    @Test
    void aRateLimitTheBodyMarksAsNotRetryableEndsThePoll() {
        AtomicInteger reads = new AtomicInteger();
        QTSError limit = failure(429, null, "{\"code\":429,\"message\":\"Plan limit\","
                + "\"reason\":\"PLAN_LIMIT\",\"retryable\":false}");

        QTSError thrown = assertThrows(QTSError.class, () -> poll(null, () -> {
            reads.incrementAndGet();
            throw limit;
        }));

        assertSame(limit, thrown);
        assertEquals(1, reads.get());
    }

    /** A wait that cannot finish inside the stage's timeout is not slept through: the timeout is reached at once. */
    @Test
    void aWaitThatWouldOutlastTheTimeoutEndsTheStageAtOnce() {
        AtomicInteger reads = new AtomicInteger();
        long started = System.nanoTime();

        QTSTimeoutError thrown = assertThrows(QTSTimeoutError.class, () -> poll(Duration.ofMillis(300), () -> {
            reads.incrementAndGet();
            throw failure(429, "3600", null);
        }));

        assertTrue(Duration.ofNanos(System.nanoTime() - started).compareTo(Duration.ofMillis(900)) < 0,
                "the stage waited for a read that could not come");
        assertEquals(1, reads.get());
        assertEquals(429, thrown.getStatusCode().orElse(-1), "the timeout says what it was waiting out");
        assertTrue(thrown.getMessage().contains("EXECUTING"));
    }

    /** With no header the wait doubles, and the timeout still has the last word. */
    @Test
    void theOwnWaitGrowsAndTheTimeoutBoundsIt() {
        AtomicInteger reads = new AtomicInteger();
        long started = System.nanoTime();

        // 1 s, then 2 s would run past 2.5 s: two reads, one wait slept through.
        assertThrows(QTSTimeoutError.class, () -> poll(Duration.ofMillis(2500), () -> {
            reads.incrementAndGet();
            throw failure(429, null, null);
        }));

        Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
        assertEquals(2, reads.get());
        assertTrue(elapsed.compareTo(Duration.ofMillis(900)) >= 0, "the first wait is one second: " + elapsed);
        assertTrue(elapsed.compareTo(Duration.ofMillis(2400)) < 0, "the second wait was slept through: " + elapsed);
    }

    /** An interrupt of the polling thread ends the wait at once, as an abort. */
    @Test
    void anInterruptEndsTheWaitAsACancellation() throws Exception {
        CountDownLatch firstRead = new CountDownLatch(1);
        AtomicReference<Throwable> ended = new AtomicReference<>();
        AtomicReference<Long> endedAt = new AtomicReference<>();
        Thread poller = new Thread(() -> {
            try {
                poll(null, () -> {
                    firstRead.countDown();
                    throw failure(429, null, null);
                });
            } catch (Throwable t) {
                ended.set(t);
                endedAt.set(System.nanoTime());
            }
        });

        poller.start();
        assertTrue(firstRead.await(5, TimeUnit.SECONDS));
        Thread.sleep(100);
        long interruptedAt = System.nanoTime();
        poller.interrupt();
        poller.join(5_000);

        assertInstanceOf(QTSCanceledError.class, ended.get());
        assertTrue(Duration.ofNanos(endedAt.get() - interruptedAt).compareTo(Duration.ofMillis(700)) < 0,
                "the wait was not cut short");
    }
}
