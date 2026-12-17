package com.ndis.scraper.parser;

import com.ndis.scraper.model.AustralianState;

/**
 * Structured representation of a parsed Australian location string.
 */
public record ParsedLocation(
        String suburb,
        AustralianState state,
        String postcode
) {
}
