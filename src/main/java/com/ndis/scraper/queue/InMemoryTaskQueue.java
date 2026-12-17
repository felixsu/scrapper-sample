package com.ndis.scraper.queue;

import com.ndis.scraper.model.ScrapeTask;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Optional;
import java.util.Queue;

/**
 * Simple in-memory FIFO {@link TaskQueue} suitable for CLI runs, demos, and unit tests.
 */
public class InMemoryTaskQueue implements TaskQueue {

    private final Queue<ScrapeTask> queue = new ArrayDeque<>();

    public InMemoryTaskQueue(Collection<ScrapeTask> tasks) {
        if (tasks != null) {
            queue.addAll(tasks);
        }
    }

    public void enqueue(ScrapeTask task) {
        queue.add(task);
    }

    @Override
    public Optional<ScrapeTask> poll() {
        return Optional.ofNullable(queue.poll());
    }

    @Override
    public int remaining() {
        return queue.size();
    }
}
