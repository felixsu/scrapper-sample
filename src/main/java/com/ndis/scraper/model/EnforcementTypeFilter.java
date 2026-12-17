package com.ndis.scraper.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Query parameter filter values for {@code ertype}.
 */
public enum EnforcementTypeFilter {
    ALL("All"),
    BANNING_ORDER("er_banning_order"),
    COMPLIANCE_NOTICE("er_compliance_notice"),
    ENFORCEABLE_UNDERTAKING("er_enforceable_undertaking"),
    REFUSAL_TO_RE_REGISTER("er_refusal_to_re_register"),
    REVOCATION_OF_REGISTRATION("er_revocation_of_registration"),
    SUSPENSION_OF_REGISTRATION("er_suspension_of_registration");

    private final String queryValue;

    EnforcementTypeFilter(String queryValue) {
        this.queryValue = queryValue;
    }

    @JsonValue
    public String getQueryValue() {
        return queryValue;
    }

    @JsonCreator
    public static EnforcementTypeFilter fromValue(String value) {
        if (value == null || value.isBlank()) {
            return ALL;
        }
        String trimmed = value.trim();
        for (EnforcementTypeFilter filter : values()) {
            if (filter.queryValue.equalsIgnoreCase(trimmed)) {
                return filter;
            }
        }
        throw new IllegalArgumentException(
                "Invalid ertype filter: '" + value + "'. Expected All or one of er_banning_order, "
                        + "er_compliance_notice, er_enforceable_undertaking, er_refusal_to_re_register, "
                        + "er_revocation_of_registration, er_suspension_of_registration");
    }
}
