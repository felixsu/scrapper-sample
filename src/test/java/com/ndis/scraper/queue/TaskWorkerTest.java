package com.ndis.scraper.queue;

import com.ndis.scraper.delivery.OutputDelivery;
import com.ndis.scraper.exception.DomStructureChangedException;
import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;
import com.ndis.scraper.model.AustralianState;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;
import com.ndis.scraper.scraper.NdisComplianceScraper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TaskWorkerTest {

    @Test
    @DisplayName("TaskWorker delivers succeeded tasks and never sends partial output for failed tasks")
    void isolatesFailuresAndPreventsPartialDelivery() {
        ScrapeTask okTask = ScrapeTask.byAbn("84650241839");
        ScrapeTask failingTask = ScrapeTask.byName("BROKEN");

        ComplianceAction sample = new ComplianceAction(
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

        NdisComplianceScraper stubScraper = new NdisComplianceScraper(null, null, null) {
            @Override
            public List<ComplianceAction> scrape(ScrapeTask task) {
                if ("BROKEN".equals(task.prov())) {
                    throw new DomStructureChangedException("https://example.test", ".view-content", "Missing container");
                }
                return List.of(sample);
            }

            @Override
            public void close() {
            }
        };

        List<String> deliveredTaskIds = new ArrayList<>();
        OutputDelivery recordingDelivery = (task, actions) -> deliveredTaskIds.add(task.taskId());

        TaskQueue queue = new InMemoryTaskQueue(List.of(okTask, failingTask));
        TaskWorker worker = new TaskWorker(queue, stubScraper, recordingDelivery);

        TaskWorker.RunSummary summary = worker.processAll();

        assertEquals(1, summary.succeeded());
        assertEquals(1, summary.failed());
        assertTrue(summary.hasFailures());
        assertEquals(List.of(okTask.taskId()), deliveredTaskIds);
    }
}
