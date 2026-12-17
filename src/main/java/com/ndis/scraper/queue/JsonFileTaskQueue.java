package com.ndis.scraper.queue;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ndis.scraper.model.ScrapeTask;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Mock/local {@link TaskQueue} backed by a JSON file containing either a JSON array
 * of task payloads or a single JSON task object.
 */
public class JsonFileTaskQueue implements TaskQueue {

    private final InMemoryTaskQueue delegate;

    public JsonFileTaskQueue(Path jsonFile, ObjectMapper objectMapper) throws IOException {
        if (!Files.exists(jsonFile)) {
            throw new IOException("Task queue file does not exist: " + jsonFile.toAbsolutePath());
        }
        String raw = Files.readString(jsonFile).trim();
        List<ScrapeTask> tasks;
        if (raw.startsWith("[")) {
            tasks = objectMapper.readValue(raw, new TypeReference<>() {});
        } else {
            tasks = List.of(objectMapper.readValue(raw, ScrapeTask.class));
        }
        this.delegate = new InMemoryTaskQueue(tasks);
    }

    @Override
    public Optional<ScrapeTask> poll() {
        return delegate.poll();
    }

    @Override
    public int remaining() {
        return delegate.remaining();
    }
}
