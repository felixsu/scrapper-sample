package com.ndis.scraper.export;

import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.EnforcementTypeFilter;
import com.ndis.scraper.model.ScrapeTask;
import com.ndis.scraper.model.StateFilter;
import com.ndis.scraper.model.StatusFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class CsvActionSourceTest {

    /** Pinned to the capture date so status filtering is deterministic. */
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-17T05:00:00Z"), ZoneId.of("Australia/Sydney"));

    private AtomicInteger downloads;
    private CsvActionSource source;

    @BeforeEach
    void setUp() {
        downloads = new AtomicInteger();
        NdisCsvExportClient stubClient = () -> {
            downloads.incrementAndGet();
            try (InputStream in = CsvActionSourceTest.class.getResourceAsStream("/ndis/real-export.csv")) {
                assertNotNull(in);
                return in.readAllBytes();
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        };
        source = new CsvActionSource(stubClient, new NdisCsvParser(FIXED_CLOCK));
    }

    @Test
    @DisplayName("Full scrape returns every usable export record and downloads only once")
    void fullScrapeReturnsAllRecordsAndCachesDownload() {
        List<ComplianceAction> first = source.scrape(ScrapeTask.fullScrape());
        List<ComplianceAction> second = source.scrape(ScrapeTask.fullScrape());

        assertEquals(11, first.size());
        assertEquals(11, second.size());
        assertEquals(1, downloads.get(), "the export must be downloaded once and cached");
    }

    @Test
    @DisplayName("ABN lookup matches on the ABN column")
    void abnLookupMatchesAbn() {
        List<ComplianceAction> actions = source.scrape(ScrapeTask.byAbn("84650241839"));

        assertEquals(1, actions.size());
        assertEquals("Stanmore Community Care Pty Ltd", actions.get(0).name());
    }

    @Test
    @DisplayName("Name lookup matches case-insensitively on a partial name")
    void nameLookupMatchesPartialName() {
        List<ComplianceAction> actions = source.scrape(ScrapeTask.byName("stanmore"));

        assertEquals(1, actions.size());
        assertEquals("84650241839", actions.get(0).abn());
    }

    @Test
    @DisplayName("Filters by state, enforcement type, status and year")
    void filtersByAllDimensions() {
        List<ComplianceAction> nsw = source.scrape(new ScrapeTask(
                "nsw", "", StateFilter.NSW, "All", EnforcementTypeFilter.ALL, StatusFilter.ALL));
        assertFalse(nsw.isEmpty());
        assertTrue(nsw.stream().allMatch(a -> a.locationState().name().equals("NSW")));

        List<ComplianceAction> banning = source.scrape(new ScrapeTask(
                "banning", "", StateFilter.ALL, "All",
                EnforcementTypeFilter.BANNING_ORDER, StatusFilter.ALL));
        assertFalse(banning.isEmpty());
        assertTrue(banning.stream().allMatch(a -> a.type() == ActionType.BANNING_ORDER));

        List<ComplianceAction> ended = source.scrape(new ScrapeTask(
                "ended", "", StateFilter.ALL, "All",
                EnforcementTypeFilter.ALL, StatusFilter.NO_LONGER_IN_FORCE));
        assertFalse(ended.isEmpty());
        assertTrue(ended.stream().allMatch(a -> a.status() == ActionStatus.NO_LONGER_IN_FORCE));

        List<ComplianceAction> y2026 = source.scrape(new ScrapeTask(
                "y2026", "", StateFilter.ALL, "2026", EnforcementTypeFilter.ALL, StatusFilter.ALL));
        assertEquals(8, y2026.size(), "8 of the 11 usable fixture rows take effect in 2026");
        assertTrue(y2026.stream().noneMatch(a -> "Refah Pty Ltd".equals(a.name())));

        List<ComplianceAction> y2025 = source.scrape(new ScrapeTask(
                "y2025", "", StateFilter.ALL, "2025", EnforcementTypeFilter.ALL, StatusFilter.ALL));
        assertEquals(1, y2025.size());
        assertEquals("My Ability Australia Pty Ltd", y2025.get(0).name());
    }

    @Test
    @DisplayName("Combined filters intersect")
    void combinedFiltersIntersect() {
        List<ComplianceAction> actions = source.scrape(new ScrapeTask(
                "sa-banning", "", StateFilter.SA, "All",
                EnforcementTypeFilter.BANNING_ORDER, StatusFilter.IN_FORCE));

        assertFalse(actions.isEmpty());
        assertTrue(actions.stream().allMatch(a ->
                a.locationState().name().equals("SA")
                        && a.type() == ActionType.BANNING_ORDER
                        && a.status() == ActionStatus.IN_FORCE));
    }

    @Test
    @DisplayName("Short numeric provider names use NAME_LOOKUP instead of exact ABN matching")
    void shortNumericProviderNameMatchesByName() {
        String csv = "Type,\"Date effective from\",\"Date no longer in force\",Name,ABN,City,State,Postcode\n"
                + "\"ER - Banning order\",\"15/12/2026 5pm\",,\"360 Care Support Pty Ltd\",84650241839,Armadale,WA,6112\n";
        CsvActionSource customSource = new CsvActionSource(
                () -> csv.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                new NdisCsvParser(FIXED_CLOCK));

        List<ComplianceAction> actions = customSource.scrape(ScrapeTask.byName("360"));
        assertEquals(1, actions.size());
        assertEquals("360 Care Support Pty Ltd", actions.get(0).name());
    }

    @Test
    @DisplayName("A filter combination with no matches yields an empty list, not an error")
    void emptyResultIsNotAnError() {
        List<ComplianceAction> actions = source.scrape(new ScrapeTask(
                "none", "", StateFilter.TAS, "All", EnforcementTypeFilter.ALL, StatusFilter.ALL));

        assertTrue(actions.isEmpty());
    }
}
