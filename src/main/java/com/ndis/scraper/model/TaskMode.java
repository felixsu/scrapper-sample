package com.ndis.scraper.model;

/**
 * The three operational scrape modes derived from a task's {@code prov} field.
 */
public enum TaskMode {
    FULL_SCRAPE,
    ABN_LOOKUP,
    NAME_LOOKUP
}
