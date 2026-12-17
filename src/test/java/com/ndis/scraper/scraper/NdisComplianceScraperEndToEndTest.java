package com.ndis.scraper.scraper;

import com.ndis.scraper.config.ScraperConfig;
import com.ndis.scraper.exception.DomStructureChangedException;
import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;
import com.ndis.scraper.model.AustralianState;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end Selenium WebDriver + ChromeDriver test against a local mock NDIS Drupal Views server.
 * Verifies explicit waiting on {@code .view-content}, {@code .view-row} extraction, pagination,
 * valid no-results handling, and strict {@link DomStructureChangedException} enforcement.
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
            if (query != null && query.contains("prov=BROKEN_DOM")) {
                html = brokenDomHtml();
            } else if (query != null && query.contains("prov=MALFORMED_ROW")) {
                html = malformedRowHtml();
            } else if (query != null && query.contains("prov=EMPTY_SEARCH")) {
                html = validEmptyResultsHtml();
            } else if (query != null && query.contains("page=1")) {
                html = pageTwoHtml();
            } else {
                html = pageOneHtml(port);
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

    @Test
    @DisplayName("Scrapes paginated NDIS Drupal .view-content/.view-row pages end-to-end in ChromeDriver")
    void scrapesPaginatedPagesEndToEnd() {
        List<ComplianceAction> actions = scraper.scrape(ScrapeTask.fullScrape());

        assertEquals(2, actions.size(), "Expected 1 record from page 1 and 1 record from page 2");

        ComplianceAction first = actions.get(0);
        assertEquals("84650241839", first.abn());
        assertEquals("Stanmore Community Care Pty Ltd", first.name());
        assertEquals(ActionType.REVOCATION_OF_REGISTRATION, first.type());
        assertEquals(ActionStatus.IN_FORCE, first.status());
        assertEquals("5pm 15 Dec 2026", first.from());
        assertNull(first.to());
        assertEquals(AustralianState.WA, first.locationState());
        assertEquals("6112", first.locationPostcode());
        assertEquals("Armadale", first.locationSuburb());
        assertTrue(first.description().contains("Registration groups:"));

        ComplianceAction second = actions.get(1);
        assertEquals("94671759130", second.abn());
        assertEquals("BLOSSOM LIVING PTY LTD trading as Blossom Living Pty Ltd", second.name());
        assertEquals(ActionType.COMPLIANCE_NOTICE, second.type());
        assertEquals(ActionStatus.NO_LONGER_IN_FORCE, second.status());
        assertEquals("5pm 13 Oct 2026", second.from());
        assertEquals("5pm 12 Nov 2026", second.to());
        assertEquals(AustralianState.VIC, second.locationState());
        assertEquals("3194", second.locationPostcode());
        assertEquals("Mentone", second.locationSuburb());
        assertTrue(second.description().contains("Date of effect:"));
    }

    @Test
    @DisplayName("Returns empty list on a valid Drupal .view-empty no-results page")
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
    @DisplayName("Throws DomStructureChangedException when a .view-row contains unparseable fields")
    void throwsWhenRowFieldsFailValidation() {
        DomStructureChangedException ex = assertThrows(
                DomStructureChangedException.class,
                () -> scraper.scrape(ScrapeTask.byName("MALFORMED_ROW"))
        );

        assertTrue(ex.getUrl().contains("prov=MALFORMED_ROW"));
        assertTrue(ex.getSelector().contains(".view-row"));
    }

    private static String pageOneHtml(int port) {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head><title>Compliance and enforcement actions | NDIS Commission</title></head>
                <body>
                  <div class="view view-compliance-and-enforcement-actions">
                    <div class="view-content">
                      <div class="view-row">
                        <h3 class="views-field-title"><span class="field-content">Stanmore Community Care Pty Ltd</span></h3>
                        <div class="views-field-field-action-status">
                          <span class="field-content">In force Revocation of registration of registered NDIS provider - from 5pm 15 Dec 2026</span>
                        </div>
                        <div class="views-field-field-abn">
                          <span class="field-content">ABN: 84650241839 <a href="?prov=84650241839">All actions for this ABN</a></span>
                        </div>
                        <div class="views-field-field-location">
                          <span class="field-content">Armadale WA 6112</span>
                        </div>
                        <div class="views-field-body">
                          <div class="field-content">
                            <p>Date of effect: 5pm 15 Dec 2026</p>
                            <p>Further information: Revocation of registration of registered NDIS provider.</p>
                            <p>Registration groups: Daily Personal Activities</p>
                          </div>
                        </div>
                      </div>
                    </div>
                    <nav class="pager" aria-label="Pagination">
                      <ul class="pager__items">
                        <li class="pager__item pager__item--next">
                          <a href="http://127.0.0.1:%d/compliance-and-enforcement-actions?prov=&amp;state=All&amp;year=All&amp;ertype=All&amp;status=All&amp;sbmt=&amp;page=1" rel="next">Next page</a>
                        </li>
                      </ul>
                    </nav>
                  </div>
                </body>
                </html>
                """.formatted(port);
    }

    private static String pageTwoHtml() {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head><title>Compliance and enforcement actions | NDIS Commission</title></head>
                <body>
                  <div class="view view-compliance-and-enforcement-actions">
                    <div class="view-content">
                      <div class="view-row">
                        <h3 class="views-field-title"><span class="field-content">BLOSSOM LIVING PTY LTD trading as Blossom Living Pty Ltd</span></h3>
                        <div class="views-field-field-action-status">
                          <span class="field-content">No longer in force Compliance notice from 5pm 13 Oct 2026 - to 5pm 12 Nov 2026</span>
                        </div>
                        <div class="views-field-field-abn">
                          <span class="field-content">94671759130 <a href="?prov=94671759130">All actions for this ABN</a></span>
                        </div>
                        <div class="views-field-field-location">
                          <span class="field-content">Mentone VIC 3194</span>
                        </div>
                        <div class="views-field-body">
                          <div class="field-content">
                            <p>Date of effect: 5pm 13 Oct 2026 to 5pm 12 Nov 2026</p>
                            <p>Further information: Compliance notice issued and subsequently satisfied.</p>
                            <p>Registration groups: Household Tasks</p>
                          </div>
                        </div>
                      </div>
                    </div>
                  </div>
                </body>
                </html>
                """;
    }

    private static String validEmptyResultsHtml() {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head><title>Compliance and enforcement actions | NDIS Commission</title></head>
                <body>
                  <div class="view view-compliance-and-enforcement-actions">
                    <div class="view-empty">
                      <p>No compliance and enforcement actions matched your search criteria.</p>
                    </div>
                  </div>
                </body>
                </html>
                """;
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

    private static String malformedRowHtml() {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head><title>Compliance and enforcement actions | NDIS Commission</title></head>
                <body>
                  <div class="view view-compliance-and-enforcement-actions">
                    <div class="view-content">
                      <div class="view-row">
                        <h3 class="views-field-title"><span class="field-content">Example Provider Pty Ltd</span></h3>
                        <div class="views-field-field-action-status">
                          <span class="field-content">Active Unrecognized sanction without date</span>
                        </div>
                        <div class="views-field-field-abn">
                          <span class="field-content">84650241839</span>
                        </div>
                        <div class="views-field-field-location">
                          <span class="field-content">Armadale WA 6112</span>
                        </div>
                        <div class="views-field-body">
                          <div class="field-content">Details text</div>
                        </div>
                      </div>
                    </div>
                  </div>
                </body>
                </html>
                """;
    }
}
