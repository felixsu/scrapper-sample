package com.ndis.scraper.delivery;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Dry-run / local output delivery used when {@code OUTPUT_ENDPOINT_URL} is not configured.
 * Writes the JSON array to {@code output/<task>.json} and optionally prints it to stdout.
 */
public class LocalFileOutputDelivery implements OutputDelivery {

    private static final Logger log = LoggerFactory.getLogger(LocalFileOutputDelivery.class);

    private final Path outputDirectory;
    private final ObjectMapper objectMapper;
    private final boolean printToStdout;

    public LocalFileOutputDelivery(Path outputDirectory, ObjectMapper objectMapper, boolean printToStdout) {
        this.outputDirectory = outputDirectory;
        this.objectMapper = objectMapper;
        this.printToStdout = printToStdout;
    }

    @Override
    public void deliver(ScrapeTask task, List<ComplianceAction> actions) throws IOException {
        Files.createDirectories(outputDirectory);
        Path targetFile = outputDirectory.resolve(task.taskId() + ".json");
        String json = objectMapper.writeValueAsString(actions);
        Files.writeString(targetFile, json + System.lineSeparator(), StandardCharsets.UTF_8);

        log.info("Dry-run/local delivery: wrote {} action(s) for task '{}' to {}",
                actions.size(), task.taskId(), targetFile.toAbsolutePath());

        if (printToStdout) {
            System.out.println("=== Output for task: " + task.taskId() + " ===");
            System.out.println(json);
        }
    }
}
