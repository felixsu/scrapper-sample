package com.ndis.scraper.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Optional;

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

    /**
     * The {@link ActionType} this filter selects, or empty when the filter is {@link #ALL}.
     */
    public Optional<ActionType> toActionType() {
        return switch (this) {
            case ALL -> Optional.empty();
            case BANNING_ORDER -> Optional.of(ActionType.BANNING_ORDER);
            case COMPLIANCE_NOTICE -> Optional.of(ActionType.COMPLIANCE_NOTICE);
            case ENFORCEABLE_UNDERTAKING -> Optional.of(ActionType.ENFORCEABLE_UNDERTAKING);
            case REFUSAL_TO_RE_REGISTER -> Optional.of(ActionType.REFUSAL_TO_RE_REGISTER);
            case REVOCATION_OF_REGISTRATION -> Optional.of(ActionType.REVOCATION_OF_REGISTRATION);
            case SUSPENSION_OF_REGISTRATION -> Optional.of(ActionType.SUSPENSION_OF_REGISTRATION);
        };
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
