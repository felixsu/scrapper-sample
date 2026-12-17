package com.ndis.scraper.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Query parameter filter values for {@code state}.
 */
public enum StateFilter {
    ALL("All"),
    ACT("ACT"),
    NSW("NSW"),
    NT("NT"),
    QLD("QLD"),
    SA("SA"),
    TAS("TAS"),
    VIC("VIC"),
    WA("WA");

    private final String queryValue;

    StateFilter(String queryValue) {
        this.queryValue = queryValue;
    }

    @JsonValue
    public String getQueryValue() {
        return queryValue;
    }

    @JsonCreator
    public static StateFilter fromValue(String value) {
        if (value == null || value.isBlank()) {
            return ALL;
        }
        String trimmed = value.trim();
        for (StateFilter filter : values()) {
            if (filter.queryValue.equalsIgnoreCase(trimmed)) {
                return filter;
            }
        }
        throw new IllegalArgumentException(
                "Invalid state filter: '" + value + "'. Expected one of: All, ACT, NSW, NT, QLD, SA, TAS, VIC, WA");
    }
}
