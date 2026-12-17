package com.ndis.scraper.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Year;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Input task payload read from the task queue or CLI.
 */
public record ScrapeTask(
        String taskId,
        String prov,
        StateFilter state,
        String year,
        EnforcementTypeFilter ertype,
        StatusFilter status
) {
    private static final int MIN_YEAR = 2018;
    private static final Pattern ELEVEN_DIGITS = Pattern.compile("^\\d{11}$");

    @JsonCreator
    public ScrapeTask(
            @JsonProperty("taskId") String taskId,
            @JsonProperty("prov") String prov,
            @JsonProperty("state") StateFilter state,
            @JsonProperty("year") String year,
            @JsonProperty("ertype") EnforcementTypeFilter ertype,
            @JsonProperty("status") StatusFilter status) {
        String normalizedProv = prov == null ? "" : prov.trim();
        StateFilter normalizedState = state == null ? StateFilter.ALL : state;
        String normalizedYear = validateAndNormalizeYear(year);
        EnforcementTypeFilter normalizedErtype = ertype == null ? EnforcementTypeFilter.ALL : ertype;
        StatusFilter normalizedStatus = status == null ? StatusFilter.ALL : status;
        String resolvedTaskId = (taskId == null || taskId.isBlank())
                ? deriveTaskId(normalizedProv, normalizedState, normalizedYear, normalizedErtype, normalizedStatus)
                : sanitizeTaskId(taskId);

        this.taskId = resolvedTaskId;
        this.prov = normalizedProv;
        this.state = normalizedState;
        this.year = normalizedYear;
        this.ertype = normalizedErtype;
        this.status = normalizedStatus;
    }

    public static ScrapeTask fullScrape() {
        return new ScrapeTask("full-scrape", "", StateFilter.ALL, "All", EnforcementTypeFilter.ALL, StatusFilter.ALL);
    }

    public static ScrapeTask byAbn(String abn) {
        if (abn == null || abn.isBlank()) {
            throw new IllegalArgumentException("ABN cannot be null or blank");
        }
        String digitsOnly = abn.replaceAll("[\\s-]+", "");
        if (!ELEVEN_DIGITS.matcher(digitsOnly).matches()) {
            throw new IllegalArgumentException("ABN must contain exactly 11 digits: '" + abn + "'");
        }
        return new ScrapeTask("abn-" + digitsOnly, digitsOnly, StateFilter.ALL, "All", EnforcementTypeFilter.ALL, StatusFilter.ALL);
    }

    public static ScrapeTask byName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Provider name cannot be null or blank");
        }
        return new ScrapeTask(null, name.trim(), StateFilter.ALL, "All", EnforcementTypeFilter.ALL, StatusFilter.ALL);
    }

    @JsonIgnore
    public TaskMode getMode() {
        if (prov.isBlank()) {
            return TaskMode.FULL_SCRAPE;
        }
        String compact = prov.replaceAll("[\\s-]+", "");
        if (ELEVEN_DIGITS.matcher(compact).matches()) {
            return TaskMode.ABN_LOOKUP;
        }
        return TaskMode.NAME_LOOKUP;
    }

    private static String validateAndNormalizeYear(String year) {
        if (year == null || year.isBlank() || "All".equalsIgnoreCase(year.trim())) {
            return "All";
        }
        String trimmed = year.trim();
        int currentYear = Year.now().getValue();
        try {
            int parsed = Integer.parseInt(trimmed);
            if (parsed < MIN_YEAR || parsed > currentYear) {
                throw new IllegalArgumentException(
                        "Invalid year filter: '" + year + "'. Expected 'All' or a year between "
                                + MIN_YEAR + " and " + currentYear);
            }
            return Integer.toString(parsed);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(
                    "Invalid year filter: '" + year + "'. Expected 'All' or a 4-digit year ("
                            + MIN_YEAR + ".." + currentYear + ")", ex);
        }
    }

    private static String deriveTaskId(
            String prov,
            StateFilter state,
            String year,
            EnforcementTypeFilter ertype,
            StatusFilter status) {
        String base;
        if (prov.isBlank()) {
            base = "full-scrape";
        } else {
            String compact = prov.replaceAll("[\\s-]+", "");
            if (ELEVEN_DIGITS.matcher(compact).matches()) {
                base = "abn-" + compact;
            } else {
                base = "name-" + prov.toLowerCase(Locale.ROOT);
            }
        }
        StringBuilder sb = new StringBuilder(base);
        if (state != StateFilter.ALL) {
            sb.append("-").append(state.getQueryValue().toLowerCase(Locale.ROOT));
        }
        if (!"All".equals(year)) {
            sb.append("-").append(year);
        }
        if (ertype != EnforcementTypeFilter.ALL) {
            sb.append("-").append(ertype.getQueryValue().toLowerCase(Locale.ROOT));
        }
        if (status != StatusFilter.ALL) {
            sb.append("-").append(status.getQueryValue().toLowerCase(Locale.ROOT));
        }
        return sanitizeTaskId(sb.toString());
    }

    private static String sanitizeTaskId(String raw) {
        String sanitized = raw.trim()
                .replaceAll("[^a-zA-Z0-9._-]+", "-")
                .replaceAll("-{2,}", "-")
                .replaceAll("^-|-$", "");
        return sanitized.isEmpty() ? "task" : sanitized;
    }
}
