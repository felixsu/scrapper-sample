package com.ndis.scraper.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/**
 * Australian states and territories as used in the NDIS Commission output schema.
 */
public enum AustralianState {
    NSW,
    VIC,
    QLD,
    TAS,
    SA,
    NT,
    WA,
    ACT;

    @JsonValue
    public String toJsonValue() {
        return name();
    }

    @JsonCreator
    public static AustralianState fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("AustralianState cannot be null or blank");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (AustralianState state : values()) {
            if (state.name().equals(normalized)) {
                return state;
            }
        }
        throw new IllegalArgumentException("Invalid Australian state: '" + value + "'");
    }
}
