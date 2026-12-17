package com.ndis.scraper.parser;

/**
 * Raw text segments extracted from a single {@code .view-row} DOM element prior to
 * strict validation and normalization into a {@link com.ndis.scraper.model.ComplianceAction}.
 */
public record RawRowData(
        String rawName,
        String rawStatusHeader,
        String rawAbn,
        String rawLocation,
        String rawDescription
) {
}
