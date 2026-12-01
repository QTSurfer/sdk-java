package com.qtsurfer.api.sdk;

import com.qtsurfer.api.sdk.errors.QTSLiveSignalCursorExpiredError;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** HTTP fixtures for conditional live reads and retained-history pagination. */
class LiveReadsTest {
    private HttpServer server;
    private QTSurfer qts;
    private final AtomicReference<String> query = new AtomicReference<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        qts = QTSurfer.builder().baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                .token("test-token").build();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void distinguishesNotModifiedFromAnEmptyBody() {
        server.createContext("/live/run", exchange -> {
            exchange.getResponseHeaders().set("ETag", "\"live-v1\"");
            if ("\"live-v1\"".equals(exchange.getRequestHeaders().getFirst("If-None-Match"))) {
                exchange.sendResponseHeaders(304, -1);
            } else {
                byte[] body = "{\"runId\":\"run\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });

        LiveRunSnapshot first = qts.getLiveRun("run", null);
        assertFalse(first.notModified());
        assertEquals("run", first.run().getRunId());
        assertEquals("\"live-v1\"", first.etag());

        LiveRunSnapshot second = qts.getLiveRun("run", first.etag());
        assertTrue(second.notModified());
        assertEquals(first.etag(), second.etag());
        assertNull(second.run());
    }

    @Test
    void keepsDirectionAndFiltersThroughAShortPage() {
        server.createContext("/live/run/signals", exchange -> {
            query.set(exchange.getRequestURI().getQuery());
            byte[] body = """
                    {"signals":[],"_links":{"next":{
                      "href":"/live/run/signals?cursor=abc&order=desc&instrumentId=XYZ&kind=BUY&limit=500"
                    }}}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        var page = qts.getLiveSignals("run", LiveSignalsQuery.builder().order("desc")
                .instrumentId("XYZ").kind("BUY").limit(500).build());
        assertTrue(page.getSignals().isEmpty());
        assertNull(page.getAvailableSinceMs());
        qts.getNextLiveSignals("run", page).orElseThrow();
        assertTrue(query.get().contains("cursor=abc"));
        assertTrue(query.get().contains("order=desc"));
        assertTrue(query.get().contains("instrumentId=XYZ"));
        assertTrue(query.get().contains("kind=BUY"));
        assertTrue(query.get().contains("limit=500"));
    }

    @Test
    void exposesTheRestartPointForAnExpiredCursor() {
        server.createContext("/live/run/signals", exchange -> {
            byte[] body = """
                    {"code":410,"message":"Cursor expired (it now starts at availableSinceMs=12345678)"}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(410, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        var error = assertThrows(QTSLiveSignalCursorExpiredError.class,
                () -> qts.getLiveSignals("run", LiveSignalsQuery.builder().cursor("old").build()));
        assertEquals(12345678L, error.getAvailableSinceMs().orElseThrow());
        assertEquals(410, error.getStatusCode().orElseThrow());
    }
}
