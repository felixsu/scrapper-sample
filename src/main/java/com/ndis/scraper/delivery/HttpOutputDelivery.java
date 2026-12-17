package com.ndis.scraper.delivery;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Delivers scraped actions as a JSON array via HTTP POST to {@code OUTPUT_ENDPOINT_URL}
 * using Java's built-in {@link HttpClient}.
 */
public class HttpOutputDelivery implements OutputDelivery {

    private static final Logger log = LoggerFactory.getLogger(HttpOutputDelivery.class);

    private final URI endpointUri;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Duration requestTimeout;

    public HttpOutputDelivery(String endpointUrl, ObjectMapper objectMapper) {
        this(
                URI.create(endpointUrl),
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build(),
                objectMapper,
                Duration.ofSeconds(30)
        );
    }

    public HttpOutputDelivery(
            URI endpointUri,
            HttpClient httpClient,
            ObjectMapper objectMapper,
            Duration requestTimeout) {
        this.endpointUri = endpointUri;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.requestTimeout = requestTimeout;
    }

    @Override
    public void deliver(ScrapeTask task, List<ComplianceAction> actions) throws IOException, InterruptedException {
        String payload = objectMapper.writeValueAsString(actions);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(endpointUri)
                .timeout(requestTimeout)
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", "application/json")
                .header("X-Scrape-Task-Id", task.taskId())
                .header("X-Scrape-Mode", task.getMode().name())
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();

        log.info("POSTing {} action(s) for task '{}' to {}", actions.size(), task.taskId(), endpointUri);
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        int statusCode = response.statusCode();
        if (statusCode < 200 || statusCode >= 300) {
            throw new IOException(String.format(
                    "Output endpoint %s rejected task '%s' with HTTP %d: %s",
                    endpointUri, task.taskId(), statusCode, response.body()));
        }

        log.info("Successfully delivered task '{}' to {} (HTTP {})", task.taskId(), endpointUri, statusCode);
    }
}
