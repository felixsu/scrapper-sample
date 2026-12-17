package com.ndis.scraper.scraper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ndis.scraper.config.ScraperConfig;
import com.ndis.scraper.delivery.JsonMapperFactory;
import com.ndis.scraper.model.EnforcementTypeFilter;
import com.ndis.scraper.model.ScrapeTask;
import com.ndis.scraper.model.StateFilter;
import com.ndis.scraper.model.StatusFilter;
import com.ndis.scraper.model.TaskMode;
import com.ndis.scraper.queue.JsonFileTaskQueue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ScrapeTaskAndUrlBuilderTest {

    private static final String BASE_URL = ScraperConfig.DEFAULT_BASE_URL;

    @Test
    @DisplayName("Builds exact unfiltered weekly full-scrape URL")
    void buildsUnfilteredFullScrapeUrl() {
        ScrapeTask task = ScrapeTask.fullScrape();
        assertEquals(TaskMode.FULL_SCRAPE, task.getMode());

        String url = NdisUrlBuilder.buildSearchUrl(BASE_URL, task);
        assertEquals(
                "https://www.ndiscommission.gov.au/compliance-and-enforcement-actions"
                        + "?prov=&state=All&year=All&ertype=All&status=All&sbmt=",
                url
        );
    }

    @Test
    @DisplayName("Builds exact filtered name-lookup URL")
    void buildsFilteredNameLookupUrl() {
        ScrapeTask task = ScrapeTask.byName("Care");
        assertEquals(TaskMode.NAME_LOOKUP, task.getMode());

        String url = NdisUrlBuilder.buildSearchUrl(BASE_URL, task);
        assertEquals(
                "https://www.ndiscommission.gov.au/compliance-and-enforcement-actions"
                        + "?prov=Care&state=All&year=All&ertype=All&status=All&sbmt=",
                url
        );
    }

    @Test
    @DisplayName("Builds ABN-lookup URL and detects ABN_LOOKUP mode")
    void buildsAbnLookupUrl() {
        ScrapeTask task = ScrapeTask.byAbn("84 650 241 839");
        assertEquals(TaskMode.ABN_LOOKUP, task.getMode());
        assertEquals("84650241839", task.prov());

        String url = NdisUrlBuilder.buildSearchUrl(BASE_URL, task);
        assertEquals(
                "https://www.ndiscommission.gov.au/compliance-and-enforcement-actions"
                        + "?prov=84650241839&state=All&year=All&ertype=All&status=All&sbmt=",
                url
        );
    }

    @Test
    @DisplayName("Encodes all query parameters cleanly when filters are active")
    void encodesCombinedFilters() {
        ScrapeTask task = new ScrapeTask(
                "wa-revocations-2026",
                "Stanmore Care",
                StateFilter.WA,
                "2026",
                EnforcementTypeFilter.REVOCATION_OF_REGISTRATION,
                StatusFilter.IN_FORCE
        );

        String url = NdisUrlBuilder.buildSearchUrl(BASE_URL, task);
        assertEquals(
                "https://www.ndiscommission.gov.au/compliance-and-enforcement-actions"
                        + "?prov=Stanmore+Care&state=WA&year=2026&ertype=er_revocation_of_registration&status=In+force&sbmt=",
                url
        );
    }

    @Test
    @DisplayName("Rejects out-of-range year filters")
    void rejectsInvalidYear() {
        assertThrows(IllegalArgumentException.class, () ->
                new ScrapeTask("bad-year", "", StateFilter.ALL, "2017",
                        EnforcementTypeFilter.ALL, StatusFilter.ALL));
        assertThrows(IllegalArgumentException.class, () ->
                new ScrapeTask("future-year", "", StateFilter.ALL, "2099",
                        EnforcementTypeFilter.ALL, StatusFilter.ALL));
    }

    @Test
    @DisplayName("Loads mock tasks from sample-tasks.json")
    void loadsSampleTasksFile() throws Exception {
        ObjectMapper mapper = JsonMapperFactory.create();
        JsonFileTaskQueue queue = new JsonFileTaskQueue(Path.of("sample-tasks.json"), mapper);

        assertEquals(3, queue.remaining());
        assertEquals(TaskMode.NAME_LOOKUP, queue.poll().orElseThrow().getMode());
        assertEquals(TaskMode.ABN_LOOKUP, queue.poll().orElseThrow().getMode());
        assertEquals(TaskMode.FULL_SCRAPE, queue.poll().orElseThrow().getMode());
        assertTrue(queue.poll().isEmpty());
    }
}
