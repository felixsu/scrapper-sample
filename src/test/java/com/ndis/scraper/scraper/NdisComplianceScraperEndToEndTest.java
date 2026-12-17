package com.ndis.scraper.scraper;

import com.ndis.scraper.config.ScraperConfig;
import com.ndis.scraper.exception.DomStructureChangedException;
import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;
import com.ndis.scraper.model.AustralianState;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.EnforcementTypeFilter;
import com.ndis.scraper.model.ScrapeTask;
import com.ndis.scraper.model.StateFilter;
import com.ndis.scraper.model.StatusFilter;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end Selenium WebDriver + ChromeDriver test against <em>real captured NDIS Commission
 * markup</em> served from a local HTTP server.
 *
 * <p>The fixtures under {@code src/test/resources/ndis} are verbatim {@code .view} blocks taken
 * from the live register, so a selector or markup change on the site breaks these tests instead
 * of passing against a hand-written mock.</p>
 */
class NdisComplianceScraperEndToEndTest {

    private static HttpServer server;
    private static String baseUrl;
    private static NdisComplianceScraper scraper;

    @BeforeAll
    static void startServerAndBrowser() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        baseUrl = "http://127.0.0.1:" + port + "/compliance-and-enforcement-actions";

        server.createContext("/compliance-and-enforcement-actions", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            String html;
            try {
                if (query != null && query.contains("prov=BROKEN_DOM")) {
                    html = brokenDomHtml();
                } else if (query != null && query.contains("prov=BAD_TYPE")) {
                    html = fixture("real-bad-type.html");
                } else if (query != null && query.contains("prov=EMPTY_SEARCH")) {
                    html = fixture("real-empty.html");
                } else if (query != null && query.contains("prov=84650241839")) {
                    html = fixture("real-abn.html");
                } else if (query != null && query.contains("page=2")) {
                    html = fixture("real-page-last.html");
                } else if (query != null && query.contains("page=1")) {
                    html = fixture("real-page2.html");
                } else {
                    html = fixture("real-page1.html");
                }
            } catch (IOException ex) {
                exchange.sendResponseHeaders(500, -1);
                exchange.close();
                return;
            }

            byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        ScraperConfig config = new ScraperConfig(
                baseUrl,
                true,
                Duration.ofSeconds(15),
                Duration.ofSeconds(3),
                Duration.ZERO,
                0,
                null,
                Path.of("output"),
                false
        );
        scraper = new NdisComplianceScraper(config, new WebDriverFactory());
    }

    @AfterAll
    static void tearDown() {
        if (scraper != null) {
            scraper.close();
        }
        if (server != null) {
            server.stop(0);
        }
    }

    private static String fixture(String name) throws IOException {
        try (InputStream in = NdisComplianceScraperEndToEndTest.class.getResourceAsStream("/ndis/" + name)) {
            assertNotNull(in, "fixture /ndis/" + name + " must be on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String brokenDomHtml() {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head><title>Unexpected Redesigned Page</title></head>
                <body>
                  <main><div class="new-react-grid"><p>Completely different layout</p></div></main>
                </body>
                </html>
                """;
    }

    @Test
    @DisplayName("Scrapes real paginated .view-content/.views-row pages end-to-end in ChromeDriver")
    void scrapesPaginatedPagesEndToEnd() {
        List<ComplianceAction> actions = scraper.scrape(ScrapeTask.fullScrape());

        assertEquals(30, actions.size(), "3 real pages of 10 rows each");

        ComplianceAction first = actions.get(0);
        assertEquals("", first.abn(), "the first real row is an individual worker carrying no ABN");
        assertEquals("MTUNGWAZI, Adrian Tafara", first.name());
        assertEquals(ActionType.BANNING_ORDER, first.type());
        assertEquals(ActionStatus.IN_FORCE, first.status());
        assertEquals("5pm 21 Dec 2026", first.from());
        assertNull(first.to());
        assertEquals(AustralianState.VIC, first.locationState());
        assertEquals("3150", first.locationPostcode());
        assertEquals("Glen Waverley", first.locationSuburb());
        assertTrue(first.description().contains("banning order was made under section 73ZN"));
    }

    @Test
    @DisplayName("Reads the real single-result ABN page")
    void scrapesRealAbnLookupPage() {
        List<ComplianceAction> actions = scraper.scrape(ScrapeTask.byAbn("84650241839"));

        assertEquals(1, actions.size());
        ComplianceAction action = actions.get(0);
        assertEquals("84650241839", action.abn());
        assertEquals("Stanmore Community Care Pty Ltd", action.name());
        assertEquals(ActionType.REVOCATION_OF_REGISTRATION, action.type());
        assertEquals(ActionStatus.IN_FORCE, action.status());
        assertEquals("5pm 15 Dec 2026", action.from());
        assertNull(action.to());
        assertEquals(AustralianState.WA, action.locationState());
        assertEquals("6112", action.locationPostcode());
        assertEquals("Armadale", action.locationSuburb());
        assertTrue(action.description().contains("can no longer operate as registered NDIS provider"));
    }

    @Test
    @DisplayName("Parses real rows that carry both 'from' and 'to' dates")
    void readsRealRowsWithEndDates() {
        List<ComplianceAction> actions = scraper.scrape(new ScrapeTask(
                "full", "", StateFilter.ALL, "All",
                EnforcementTypeFilter.ALL, StatusFilter.ALL));

        assertEquals(30, actions.size());
        List<ComplianceAction> withEndDate = actions.stream().filter(a -> a.to() != null).toList();
        assertFalse(withEndDate.isEmpty(), "at least one real row must expose an end date");
        assertTrue(withEndDate.stream().allMatch(a -> a.to().matches(".*\\d{4}$")));

        // The live register shows in-force actions that still carry an end date (for example a
        // temporary banning order with an expiry), so status and 'to' are independent.
        assertTrue(withEndDate.stream().anyMatch(a -> a.status() == ActionStatus.IN_FORCE),
                "real data contains in-force rows with an end date");
    }

    @Test
    @DisplayName("Returns empty list on the real .view-empty no-results page")
    void returnsEmptyListOnValidNoResultsPage() {
        List<ComplianceAction> actions = scraper.scrape(ScrapeTask.byName("EMPTY_SEARCH"));
        assertTrue(actions.isEmpty());
    }

    @Test
    @DisplayName("Throws DomStructureChangedException when .view-content is missing and not a no-results page")
    void throwsWhenViewContentMissing() {
        DomStructureChangedException ex = assertThrows(
                DomStructureChangedException.class,
                () -> scraper.scrape(ScrapeTask.byName("BROKEN_DOM"))
        );

        assertEquals(".view-content", ex.getSelector());
        assertTrue(ex.getUrl().contains("prov=BROKEN_DOM"));
    }

    @Test
    @DisplayName("Throws DomStructureChangedException when a real row carries an unsupported action type")
    void throwsWhenRowFieldsFailValidation() {
        DomStructureChangedException ex = assertThrows(
                DomStructureChangedException.class,
                () -> scraper.scrape(ScrapeTask.byName("BAD_TYPE"))
        );

        assertTrue(ex.getUrl().contains("prov=BAD_TYPE"));
        assertTrue(ex.getMessage().contains("ActionType"), ex.getMessage());
    }
}
