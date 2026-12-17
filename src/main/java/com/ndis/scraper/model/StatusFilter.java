package com.ndis.scraper.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Query parameter filter values for {@code status}.
 */
public enum StatusFilter {
    ALL("All"),
    IN_FORCE("In force"),
    NO_LONGER_IN_FORCE("No longer in force");

    private final String queryValue;

    StatusFilter(String queryValue) {
        this.queryValue = queryValue;
    }

    @JsonValue
    public String getQueryValue() {
        return queryValue;
    }

    @JsonCreator
    public static StatusFilter fromValue(String value) {
        if (value == null || value.isBlank()) {
            return ALL;
        }
        String trimmed = value.trim().replaceAll("\\s+", " ");
        for (StatusFilter filter : values()) {
            if (filter.queryValue.equalsIgnoreCase(trimmed)) {
                return filter;
            }
        }
        throw new IllegalArgumentException(
                "Invalid status filter: '" + value + "'. Expected one of: All, In force, No longer in force");
    }
}
