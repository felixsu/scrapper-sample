package com.ndis.scraper.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.util.Objects;

/**
 * Output schema POJO/record representing a single NDIS Commission compliance
 * or enforcement action, serialized as elements of a JSON array per task.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
@JsonPropertyOrder({
        "abn",
        "name",
        "type",
        "status",
        "from",
        "to",
        "locationState",
        "locationPostcode",
        "locationSuburb",
        "description"
})
public record ComplianceAction(
        String abn,
        String name,
        ActionType type,
        ActionStatus status,
        String from,
        String to,
        AustralianState locationState,
        String locationPostcode,
        String locationSuburb,
        String description
) {
    public ComplianceAction {
        Objects.requireNonNull(abn, "abn must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(from, "from must not be null");
        // 'to' is nullable by design (e.g., revocations have no end date)
        Objects.requireNonNull(locationState, "locationState must not be null");
        Objects.requireNonNull(locationPostcode, "locationPostcode must not be null");
        Objects.requireNonNull(locationSuburb, "locationSuburb must not be null");
        Objects.requireNonNull(description, "description must not be null");
    }
}
