package com.ndis.scraper.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/**
 * Validated NDIS Commission compliance and enforcement action types.
 */
public enum ActionType {
    BANNING_ORDER("Banning order"),
    COMPLIANCE_NOTICE("Compliance notice"),
    ENFORCEABLE_UNDERTAKING("Enforceable undertaking"),
    REFUSAL_TO_RE_REGISTER("Refusal to re-register"),
    REVOCATION_OF_REGISTRATION("Revocation of registration"),
    SUSPENSION_OF_REGISTRATION("Suspension of registration");

    private final String label;

    ActionType(String label) {
        this.label = label;
    }

    @JsonValue
    public String getLabel() {
        return label;
    }

    @JsonCreator
    public static ActionType fromLabel(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("ActionType cannot be null or blank");
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        for (ActionType type : values()) {
            if (type.label.equalsIgnoreCase(normalized)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unsupported ActionType: '" + value + "'");
    }

    /**
     * Matches an action type appearing at the start of or inside a heading string,
     * e.g. "Revocation of registration of registered NDIS provider".
     */
    public static ActionType matchPrefix(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String normalized = text.trim().replaceAll("\\s+", " ");
        String lower = normalized.toLowerCase(Locale.ROOT);
        for (ActionType type : values()) {
            if (lower.startsWith(type.label.toLowerCase(Locale.ROOT))) {
                return type;
            }
        }
        return null;
    }
}
