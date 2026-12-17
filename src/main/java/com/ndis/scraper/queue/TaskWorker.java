package com.ndis.scraper.queue;

import com.ndis.scraper.delivery.OutputDelivery;
import com.ndis.scraper.exception.DomStructureChangedException;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;
import com.ndis.scraper.scraper.NdisComplianceScraper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Queue-processing worker loop that consumes {@link ScrapeTask} items, invokes
 * {@link NdisComplianceScraper}, and delivers validated JSON results via {@link OutputDelivery}.
 *
 * <p>Never delivers partial or corrupt output if a task fails or triggers
 * {@link DomStructureChangedException}.</p>
 */
public class TaskWorker {

    private static final Logger log = LoggerFactory.getLogger(TaskWorker.class);

    private final TaskQueue taskQueue;
    private final NdisComplianceScraper scraper;
    private final OutputDelivery delivery;

    public TaskWorker(TaskQueue taskQueue, NdisComplianceScraper scraper, OutputDelivery delivery) {
        this.taskQueue = taskQueue;
        this.scraper = scraper;
        this.delivery = delivery;
    }

    public RunSummary processAll() {
        int succeeded = 0;
        int failed = 0;
        List<String> failureMessages = new ArrayList<>();

        log.info("Starting queue processing loop ({} task(s) queued)...", taskQueue.remaining());

        Optional<ScrapeTask> next;
        while ((next = taskQueue.poll()).isPresent()) {
            ScrapeTask task = next.get();
            try {
                log.info("Processing task '{}' (mode={}, prov='{}', state={}, year={}, ertype={}, status={})",
                        task.taskId(),
                        task.getMode(),
                        task.prov(),
                        task.state().getQueryValue(),
                        task.year(),
                        task.ertype().getQueryValue(),
                        task.status().getQueryValue());

                List<ComplianceAction> actions = scraper.scrape(task);
                delivery.deliver(task, actions);
                succeeded++;
                log.info("Completed task '{}' with {} action(s).", task.taskId(), actions.size());
            } catch (DomStructureChangedException ex) {
                failed++;
                String error = "Task '" + task.taskId() + "' aborted due to DOM/format change: " + ex.getMessage();
                failureMessages.add(error);
                log.error("{} (No partial output was sent.)", error);
            } catch (Exception ex) {
                failed++;
                String error = "Task '" + task.taskId() + "' failed: " + ex.getMessage();
                failureMessages.add(error);
                log.error("{} (No partial output was sent.)", error, ex);
            }
        }

        log.info("Queue processing finished: {} succeeded, {} failed.", succeeded, failed);
        return new RunSummary(succeeded, failed, List.copyOf(failureMessages));
    }

    public record RunSummary(int succeeded, int failed, List<String> failureMessages) {
        public boolean hasFailures() {
            return failed > 0;
        }
    }
}
