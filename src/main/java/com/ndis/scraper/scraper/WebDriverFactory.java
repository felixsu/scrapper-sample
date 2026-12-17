package com.ndis.scraper.scraper;

import com.ndis.scraper.config.ScraperConfig;
import org.openqa.selenium.PageLoadStrategy;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Creates configured {@link ChromeDriver} instances using Selenium 4's built-in
 * Selenium Manager, which automatically resolves and manages the matching ChromeDriver binary.
 */
public class WebDriverFactory {

    private static final Logger log = LoggerFactory.getLogger(WebDriverFactory.class);

    public WebDriver createChromeDriver(ScraperConfig config) {
        ChromeOptions options = new ChromeOptions();
        options.setPageLoadStrategy(PageLoadStrategy.NORMAL);

        if (config.headless()) {
            options.addArguments("--headless=new");
        }
        options.addArguments(
                "--window-size=1440,1080",
                "--disable-gpu",
                "--no-sandbox",
                "--disable-dev-shm-usage",
                "--lang=en-AU"
        );

        log.info("Initializing ChromeDriver (headless={}) via Selenium Manager...", config.headless());
        ChromeDriver driver = new ChromeDriver(options);
        driver.manage().timeouts().pageLoadTimeout(config.pageLoadTimeout());
        return driver;
    }
}
