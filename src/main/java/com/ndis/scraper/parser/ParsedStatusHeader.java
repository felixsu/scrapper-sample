package com.ndis.scraper.parser;

import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;

/**
 * Structured representation of an NDIS action header containing status, type, and effective dates.
 */
public record ParsedStatusHeader(
        ActionStatus status,
        ActionType type,
        String from,
        String to
) {
}
