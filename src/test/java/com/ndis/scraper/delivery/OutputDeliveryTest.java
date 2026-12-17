package com.ndis.scraper.delivery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;
import com.ndis.scraper.model.AustralianState;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class OutputDeliveryTest {

    private final ObjectMapper mapper = JsonMapperFactory.create();

    private static ComplianceAction sampleAction() {
        return new ComplianceAction(
                "84650241839",
                "Stanmore Community Care Pty Ltd",
                ActionType.REVOCATION_OF_REGISTRATION,
                ActionStatus.IN_FORCE,
                "5pm 15 Dec 2026",
                null,
                AustralianState.WA,
                "6112",
                "Armadale",
                "Date of effect: 5pm 15 Dec 2026"
        );
    }

    @Test
    @DisplayName("LocalFileOutputDelivery writes JSON array to <outputDir>/<taskId>.json")
    void writesLocalJsonFile(@TempDir Path tempDir) throws Exception {
        LocalFileOutputDelivery delivery = new LocalFileOutputDelivery(tempDir, mapper, false);
        ScrapeTask task = ScrapeTask.byAbn("84650241839");

        delivery.deliver(task, List.of(sampleAction()));

        Path written = tempDir.resolve("abn-84650241839.json");
        assertTrue(Files.exists(written));

        JsonNode parsed = mapper.readTree(Files.readString(written));
        assertTrue(parsed.isArray());
        assertEquals(1, parsed.size());
        assertEquals("84650241839", parsed.get(0).get("abn").asText());
        assertTrue(parsed.get(0).get("to").isNull());
    }

    @Test
    @DisplayName("HttpOutputDelivery POSTs JSON array via java.net.http.HttpClient")
    void postsJsonArrayToHttpEndpoint() throws Exception {
        AtomicReference<String> receivedBody = new AtomicReference<>();
        AtomicReference<String> receivedContentType = new AtomicReference<>();
        AtomicReference<String> receivedTaskIdHeader = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ingest", exchange -> {
            receivedContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            receivedTaskIdHeader.set(exchange.getRequestHeaders().getFirst("X-Scrape-Task-Id"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });
        server.start();

        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/ingest";
            HttpOutputDelivery delivery = new HttpOutputDelivery(endpoint, mapper);
            ScrapeTask task = ScrapeTask.byAbn("84650241839");

            delivery.deliver(task, List.of(sampleAction()));

            assertNotNull(receivedContentType.get());
            assertTrue(receivedContentType.get().startsWith("application/json"));
            assertEquals("abn-84650241839", receivedTaskIdHeader.get());

            JsonNode bodyJson = mapper.readTree(receivedBody.get());
            assertTrue(bodyJson.isArray());
            assertEquals(1, bodyJson.size());
            assertEquals("Revocation of registration", bodyJson.get(0).get("type").asText());
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("HttpOutputDelivery throws IOException on non-2xx HTTP status")
    void throwsOnHttpErrorStatus() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ingest", exchange -> {
            byte[] resp = "Server error".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });
        server.start();

        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/ingest";
            HttpOutputDelivery delivery = new HttpOutputDelivery(endpoint, mapper);

            assertThrows(IOException.class,
                    () -> delivery.deliver(ScrapeTask.fullScrape(), List.of(sampleAction())));
        } finally {
            server.stop(0);
        }
    }
}
