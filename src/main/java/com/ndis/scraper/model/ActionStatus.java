package com.ndis.scraper.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Validated NDIS Commission enforcement action statuses.
 */
public enum ActionStatus {
    IN_FORCE("In force"),
    NO_LONGER_IN_FORCE("No longer in force");

    private final String label;

    ActionStatus(String label) {
        this.label = label;
    }

    @JsonValue
    public String getLabel() {
        return label;
    }

    @JsonCreator
    public static ActionStatus fromLabel(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("ActionStatus cannot be null or blank");
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        for (ActionStatus status : values()) {
            if (status.label.equalsIgnoreCase(normalized)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unsupported ActionStatus: '" + value + "'");
    }
}
