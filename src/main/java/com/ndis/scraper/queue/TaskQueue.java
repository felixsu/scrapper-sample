package com.ndis.scraper.queue;

import com.ndis.scraper.model.ScrapeTask;

import java.util.Optional;

/**
 * Abstraction over a queue of {@link ScrapeTask} payloads.
 *
 * <p>Local runs can use {@link JsonFileTaskQueue} or {@link InMemoryTaskQueue};
 * production deployments can plug in SQS, RabbitMQ, Kafka, or an HTTP polling queue.</p>
 */
public interface TaskQueue {

    /**
     * Retrieves and removes the next task from the queue, or returns empty if none remain.
     */
    Optional<ScrapeTask> poll();

    /**
     * Returns the current number of pending tasks, if known.
     */
    int remaining();
}
