package com.ndis.scraper.scraper;

import com.ndis.scraper.config.ScraperConfig;
import com.ndis.scraper.exception.DomStructureChangedException;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;
import com.ndis.scraper.parser.ActionTextParser;
import com.ndis.scraper.parser.RawRowData;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Selenium WebDriver scraper for the Australian NDIS Commission Compliance &amp; Enforcement Actions page.
 *
 * <p>Supports all three modes (full paginated scrape, ABN lookup, and name lookup), waits explicitly
 * for {@code .view-content}, validates against unexpected DOM changes, and traverses pagination
 * until no next page remains.</p>
 */
public class NdisComplianceScraper implements ActionSource {

    private static final Logger log = LoggerFactory.getLogger(NdisComplianceScraper.class);

    public static final String VIEW_CONTENT_SELECTOR = ".view-content";
    public static final String VIEW_ROW_SELECTOR = ".views-row";
    public static final String VIEW_EMPTY_SELECTOR = ".view-empty";
    public static final String NEXT_PAGE_SELECTOR =
            "nav.pager li.pager__item--next a, ul.pager__items li.pager__item--next a, "
                    + "li.pager-next a, a[rel='next']";

    private final ScraperConfig config;
    private final WebDriver driver;
    private final NdisDomRowExtractor rowExtractor;

    public NdisComplianceScraper(ScraperConfig config, WebDriverFactory driverFactory) {
        this(config, driverFactory.createChromeDriver(config), new NdisDomRowExtractor());
    }

    public NdisComplianceScraper(ScraperConfig config, WebDriver driver, NdisDomRowExtractor rowExtractor) {
        this.config = config;
        this.driver = driver;
        this.rowExtractor = rowExtractor;
    }

    /**
     * Executes a single {@link ScrapeTask} across all matching paginated pages.
     *
     * @throws DomStructureChangedException if the page structure or field format deviates from expectations
     */
    public List<ComplianceAction> scrape(ScrapeTask task) {
        String initialUrl = NdisUrlBuilder.buildSearchUrl(config.baseUrl(), task);
        log.info("Starting task '{}' (mode={}): {}", task.taskId(), task.getMode(), initialUrl);

        driver.get(initialUrl);

        List<ComplianceAction> results = new ArrayList<>();
        Set<String> visitedUrls = new HashSet<>();
        int pageNumber = 1;

        while (true) {
            String currentUrl = driver.getCurrentUrl();
            visitedUrls.add(currentUrl);

            PageState pageState = waitForResultsOrEmptyState(currentUrl);
            if (pageState == PageState.VALID_NO_RESULTS) {
                log.info("Task '{}' returned a valid empty-results page on page {} ({})",
                        task.taskId(), pageNumber, currentUrl);
                break;
            }

            WebElement viewContent = driver.findElement(By.cssSelector(VIEW_CONTENT_SELECTOR));
            List<WebElement> rows = viewContent.findElements(By.cssSelector(VIEW_ROW_SELECTOR));
            if (rows.isEmpty()) {
                throw new DomStructureChangedException(
                        currentUrl,
                        VIEW_CONTENT_SELECTOR + " " + VIEW_ROW_SELECTOR,
                        "Container '.view-content' was present, but contained zero '"
                                + VIEW_ROW_SELECTOR + "' elements",
                        viewContent.getText());
            }

            log.info("Task '{}' page {}: found {} '{}' item(s)",
                    task.taskId(), pageNumber, rows.size(), VIEW_ROW_SELECTOR);

            for (int i = 0; i < rows.size(); i++) {
                WebElement row = rows.get(i);
                expandCollapsedDetailsIfPresent(row);
                String rowSelector = VIEW_CONTENT_SELECTOR + " " + VIEW_ROW_SELECTOR + ":nth-of-type(" + (i + 1) + ")";
                RawRowData rawRow = rowExtractor.extract(row, i, currentUrl);
                ComplianceAction action = ActionTextParser.parseRow(rawRow, currentUrl, rowSelector);
                results.add(action);
            }

            if (config.maxPages() > 0 && pageNumber >= config.maxPages()) {
                log.info("Task '{}' reached configured maxPages={}, stopping pagination.",
                        task.taskId(), config.maxPages());
                break;
            }

            WebElement nextLink = findNextPageLink();
            if (nextLink == null) {
                log.info("Task '{}' completed pagination after {} page(s) ({} total actions).",
                        task.taskId(), pageNumber, results.size());
                break;
            }

            String nextHref = nextLink.getDomProperty("href");
            if (nextHref != null && !nextHref.isBlank() && visitedUrls.contains(nextHref)) {
                throw new DomStructureChangedException(
                        currentUrl, NEXT_PAGE_SELECTOR,
                        "Pagination loop detected: next link points to already-visited URL " + nextHref);
            }

            politeDelay();
            navigateToNextPage(nextLink, nextHref, viewContent);
            pageNumber++;
        }

        return results;
    }

    private PageState waitForResultsOrEmptyState(String currentUrl) {
        WebDriverWait wait = new WebDriverWait(driver, config.explicitWaitTimeout());
        try {
            return wait.until(webDriver -> {
                List<WebElement> viewContents = webDriver.findElements(By.cssSelector(VIEW_CONTENT_SELECTOR));
                if (!viewContents.isEmpty() && viewContents.get(0).isDisplayed()) {
                    return PageState.HAS_VIEW_CONTENT;
                }
                if (isValidNoResultsPage(webDriver)) {
                    return PageState.VALID_NO_RESULTS;
                }
                return null;
            });
        } catch (TimeoutException ex) {
            String title = safePageTitle();
            throw new DomStructureChangedException(
                    currentUrl,
                    VIEW_CONTENT_SELECTOR,
                    "Timed out after " + config.explicitWaitTimeout().toSeconds()
                            + "s waiting for '.view-content' and no valid empty-results indicator was found"
                            + " (page title='" + title + "')",
                    extractBodySnippet(),
                    ex);
        }
    }

    /**
     * Checks for genuine Drupal Views "no results" markup so empty searches return {@code []}
     * while broken pages or changed layouts still trigger {@link DomStructureChangedException}.
     */
    private boolean isValidNoResultsPage(WebDriver webDriver) {
        List<WebElement> emptyContainers = webDriver.findElements(By.cssSelector(VIEW_EMPTY_SELECTOR));
        for (WebElement empty : emptyContainers) {
            String text = empty.getText();
            if (text != null && !text.isBlank()) {
                return true;
            }
        }
        // Some Drupal views render an empty message directly inside the view wrapper without .view-empty
        List<WebElement> viewWrappers = webDriver.findElements(
                By.cssSelector(".view-compliance-and-enforcement-actions, .views-element-container, .view"));
        for (WebElement wrapper : viewWrappers) {
            String text = wrapper.getText();
            if (text != null) {
                String lower = text.toLowerCase();
                if (lower.contains("no results")
                        || lower.contains("no compliance")
                        || lower.contains("no enforcement")
                        || lower.contains("0 results")
                        || lower.contains("no matching")) {
                    return true;
                }
            }
        }
        return false;
    }

    private void expandCollapsedDetailsIfPresent(WebElement row) {
        List<WebElement> expandableToggles = row.findElements(
                By.cssSelector("button[aria-expanded='false'], summary, .accordion-button.collapsed"));
        for (WebElement toggle : expandableToggles) {
            try {
                if (toggle.isDisplayed() && toggle.isEnabled()) {
                    ((JavascriptExecutor) driver).executeScript("arguments[0].click();", toggle);
                }
            } catch (Exception ignored) {
                // Ignore non-interactive elements; strict extraction below validates required content.
            }
        }
    }

    private WebElement findNextPageLink() {
        List<WebElement> candidates = driver.findElements(By.cssSelector(NEXT_PAGE_SELECTOR));
        for (WebElement link : candidates) {
            String href = link.getDomProperty("href");
            if (href != null && !href.isBlank() && link.isDisplayed()) {
                return link;
            }
        }
        return null;
    }

    private void navigateToNextPage(WebElement nextLink, String nextHref, WebElement previousViewContent) {
        if (nextHref != null && !nextHref.isBlank()) {
            log.debug("Navigating to next page: {}", nextHref);
            driver.get(nextHref);
        } else {
            log.debug("Clicking next page element");
            nextLink.click();
            new WebDriverWait(driver, config.explicitWaitTimeout())
                    .until(d -> {
                        try {
                            return !previousViewContent.isDisplayed();
                        } catch (Exception stale) {
                            return true;
                        }
                    });
        }
    }

    private void politeDelay() {
        long millis = config.politeDelayBetweenPages().toMillis();
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private String safePageTitle() {
        try {
            return driver.getTitle();
        } catch (Exception ex) {
            return "<unavailable>";
        }
    }

    private String extractBodySnippet() {
        try {
            List<WebElement> bodies = driver.findElements(By.tagName("body"));
            if (!bodies.isEmpty()) {
                return bodies.get(0).getText();
            }
        } catch (Exception ignored) {
            // ignore
        }
        return "";
    }

    @Override
    public void close() {
        if (driver != null) {
            log.info("Shutting down ChromeDriver.");
            driver.quit();
        }
    }

    private enum PageState {
        HAS_VIEW_CONTENT,
        VALID_NO_RESULTS
    }
}
