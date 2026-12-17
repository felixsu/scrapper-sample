package com.ndis.scraper.config;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

/**
 * Runtime configuration for the NDIS Commission scraper.
 */
public record ScraperConfig(
        String baseUrl,
        boolean headless,
        Duration pageLoadTimeout,
        Duration explicitWaitTimeout,
        Duration politeDelayBetweenPages,
        int maxPages,
        String outputEndpointUrl,
        Path localOutputDirectory,
        boolean printJsonToStdout
) {
    public static final String DEFAULT_BASE_URL =
            "https://www.ndiscommission.gov.au/compliance-and-enforcement-actions";

    public static ScraperConfig fromEnvironment() {
        String baseUrl = envOrDefault("NDIS_BASE_URL", DEFAULT_BASE_URL);
        boolean headless = Boolean.parseBoolean(envOrDefault("SCRAPER_HEADLESS", "true"));
        int pageLoadSec = Integer.parseInt(envOrDefault("SCRAPER_PAGE_LOAD_TIMEOUT_SEC", "45"));
        int waitSec = Integer.parseInt(envOrDefault("SCRAPER_WAIT_TIMEOUT_SEC", "20"));
        long delayMs = Long.parseLong(envOrDefault("SCRAPER_PAGE_DELAY_MS", "500"));
        int maxPages = Integer.parseInt(envOrDefault("SCRAPER_MAX_PAGES", "0"));
        String endpoint = System.getenv("OUTPUT_ENDPOINT_URL");
        if (endpoint != null && endpoint.isBlank()) {
            endpoint = null;
        }
        Path outputDir = Path.of(envOrDefault("SCRAPER_OUTPUT_DIR", "output"));
        boolean printStdout = Boolean.parseBoolean(envOrDefault("SCRAPER_PRINT_STDOUT", "false"));

        return new ScraperConfig(
                baseUrl,
                headless,
                Duration.ofSeconds(pageLoadSec),
                Duration.ofSeconds(waitSec),
                Duration.ofMillis(delayMs),
                maxPages,
                endpoint,
                outputDir,
                printStdout
        );
    }

    public Optional<String> outputEndpoint() {
        return Optional.ofNullable(outputEndpointUrl).filter(s -> !s.isBlank());
    }

    public ScraperConfig withHeadless(boolean headless) {
        return new ScraperConfig(baseUrl, headless, pageLoadTimeout, explicitWaitTimeout,
                politeDelayBetweenPages, maxPages, outputEndpointUrl, localOutputDirectory, printJsonToStdout);
    }

    public ScraperConfig withOutputEndpointUrl(String endpointUrl) {
        String normalized = (endpointUrl == null || endpointUrl.isBlank()) ? null : endpointUrl.trim();
        return new ScraperConfig(baseUrl, headless, pageLoadTimeout, explicitWaitTimeout,
                politeDelayBetweenPages, maxPages, normalized, localOutputDirectory, printJsonToStdout);
    }

    public ScraperConfig withLocalOutputDirectory(Path outputDir) {
        return new ScraperConfig(baseUrl, headless, pageLoadTimeout, explicitWaitTimeout,
                politeDelayBetweenPages, maxPages, outputEndpointUrl, outputDir, printJsonToStdout);
    }

    public ScraperConfig withMaxPages(int maxPages) {
        return new ScraperConfig(baseUrl, headless, pageLoadTimeout, explicitWaitTimeout,
                politeDelayBetweenPages, maxPages, outputEndpointUrl, localOutputDirectory, printJsonToStdout);
    }

    public ScraperConfig withPrintJsonToStdout(boolean printJsonToStdout) {
        return new ScraperConfig(baseUrl, headless, pageLoadTimeout, explicitWaitTimeout,
                politeDelayBetweenPages, maxPages, outputEndpointUrl, localOutputDirectory, printJsonToStdout);
    }

    private static String envOrDefault(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value == null || value.isBlank()) ? defaultValue : value.trim();
    }
}
