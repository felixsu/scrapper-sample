package com.ndis.scraper.delivery;

import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;

import java.io.IOException;
import java.util.List;

/**
 * Delivers scraped {@link ComplianceAction} results for a completed {@link ScrapeTask}.
 */
public interface OutputDelivery {

    void deliver(ScrapeTask task, List<ComplianceAction> actions) throws IOException, InterruptedException;
}
