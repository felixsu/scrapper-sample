package com.ndis.scraper.scraper;

import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;

import java.util.List;

/**
 * A source of {@link ComplianceAction} records for a given {@link ScrapeTask}.
 *
 * <p>Implementations decide how records are obtained (browser-backed HTML scraping or a bulk
 * data export); the queue worker and output delivery are agnostic to the transport.</p>
 */
public interface ActionSource extends AutoCloseable {

    /**
     * Returns every action matching {@code task}.
     *
     * @throws com.ndis.scraper.exception.DomStructureChangedException if the underlying
     *         markup or record format deviates from the expected contract
     */
    List<ComplianceAction> scrape(ScrapeTask task);

    @Override
    default void close() {
        // Most sources hold no closeable resources.
    }
}
