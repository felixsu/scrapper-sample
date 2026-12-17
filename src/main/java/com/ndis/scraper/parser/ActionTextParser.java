package com.ndis.scraper.parser;

import com.ndis.scraper.exception.DomStructureChangedException;
import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;
import com.ndis.scraper.model.AustralianState;
import com.ndis.scraper.model.ComplianceAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure, deterministic parser for NDIS Commission compliance &amp; enforcement action fields.
 *
 * <p>Every parse method enforces strict format/enum validation and throws
 * {@link DomStructureChangedException} with the failing URL and selector if the
 * webpage text deviates from expected patterns.</p>
 */
public final class ActionTextParser {

    private static final Logger log = LoggerFactory.getLogger(ActionTextParser.class);

    private static final Pattern ABN_LINK_TEXT = Pattern.compile(
            "(?i)\\bAll\\s+actions\\s+for\\s+this\\s+ABN\\b");
    private static final Pattern ABN_LABEL_PREFIX = Pattern.compile(
            "(?i)^\\s*ABN\\s*:?\\s*");
    private static final Pattern ABN_ELEVEN_DIGITS = Pattern.compile("^\\d{11}$");
    private static final Pattern CONTAINS_DIGIT = Pattern.compile(".*\\d.*");

    private static final Pattern LOCATION_LABEL_PREFIX = Pattern.compile(
            "(?i)^\\s*(?:Location|Address|Head\\s+office)\\s*:?\\s*");
    private static final Pattern LOCATION_PATTERN = Pattern.compile(
            "^(?<suburb>.+?)[,\\s]+(?<state>[A-Za-z]{2,3})\\s+(?<postcode>\\d{4})$");

    private static final Pattern FROM_TO_PATTERN = Pattern.compile(
            "(?i)\\bfrom\\s+(?<from>.+?)\\s*(?:[-–—]\\s*)?\\bto\\s+(?<to>.+)$");
    private static final Pattern FROM_ONLY_PATTERN = Pattern.compile(
            "(?i)\\bfrom\\s+(?<from>.+)$");

    private static final Pattern NAME_LABEL_PREFIX = Pattern.compile(
            "(?i)^\\s*(?:Provider|Name|Entity)\\s*:?\\s*");

    /**
     * Statuses sorted longest-first so "No longer in force" is always tested before "In force".
     */
    private static final List<ActionStatus> STATUSES_LONGEST_FIRST = Arrays.stream(ActionStatus.values())
            .sorted(Comparator.comparingInt((ActionStatus s) -> s.getLabel().length()).reversed())
            .toList();

    /**
     * Action types sorted longest-first to avoid any prefix ambiguity.
     */
    private static final List<ActionType> TYPES_LONGEST_FIRST = Arrays.stream(ActionType.values())
            .sorted(Comparator.comparingInt((ActionType t) -> t.getLabel().length()).reversed())
            .toList();

    private ActionTextParser() {
    }

    /**
     * Assembles and strictly validates a {@link ComplianceAction} from extracted raw row strings.
     */
    public static ComplianceAction parseRow(RawRowData raw, String url, String rowSelector) {
        if (raw == null) {
            throw new DomStructureChangedException(url, rowSelector, "Raw row data is null");
        }
        String name = parseName(raw.rawName(), url, rowSelector + " [name]");
        ParsedStatusHeader header = parseStatusHeader(
                raw.rawStatusHeader(), url, rowSelector + " [status/type/dates]");
        String abn = parseAbnOptional(raw.rawAbn(), url, rowSelector + " [abn]");
        ParsedLocation location = parseLocation(raw.rawLocation(), url, rowSelector + " [location]");
        String description = parseDescription(raw.rawDescription(), url, rowSelector + " [description]");

        return new ComplianceAction(
                abn,
                name,
                header.type(),
                header.status(),
                header.from(),
                header.to(),
                location.state(),
                location.postcode(),
                location.suburb(),
                description
        );
    }

    /**
     * Parses a combined status/type/date header such as:
     * <ul>
     *   <li>{@code "In force Revocation of registration of registered NDIS provider - from 5pm 15 Dec 2026"}</li>
     *   <li>{@code "No longer in force Compliance notice from 5pm 13 Oct 2026 - to 5pm 12 Nov 2026"}</li>
     * </ul>
     */
    public static ParsedStatusHeader parseStatusHeader(String rawHeader, String url, String selector) {
        String normalized = normalizeInlineWhitespace(rawHeader);
        if (normalized.isEmpty()) {
            throw new DomStructureChangedException(
                    url, selector, "Status/type/date header is missing or blank", rawHeader);
        }

        // 1. Parse leading status ("In force" | "No longer in force")
        ActionStatus matchedStatus = null;
        String remainderAfterStatus = null;
        String lower = normalized.toLowerCase(Locale.ROOT);
        for (ActionStatus candidate : STATUSES_LONGEST_FIRST) {
            String labelLower = candidate.getLabel().toLowerCase(Locale.ROOT);
            if (lower.startsWith(labelLower)) {
                int endIdx = candidate.getLabel().length();
                if (endIdx == normalized.length() || !Character.isLetterOrDigit(normalized.charAt(endIdx))) {
                    matchedStatus = candidate;
                    remainderAfterStatus = normalized.substring(endIdx)
                            .replaceFirst("^[\\s:–—-]+", "")
                            .trim();
                    break;
                }
            }
        }
        if (matchedStatus == null) {
            throw new DomStructureChangedException(
                    url, selector,
                    "Failed to parse action status (expected 'In force' or 'No longer in force')",
                    rawHeader);
        }

        // 2. Parse action type (validated enum)
        ActionType matchedType = null;
        String remainderAfterType = null;
        String lowerRemainder = remainderAfterStatus.toLowerCase(Locale.ROOT);
        for (ActionType candidate : TYPES_LONGEST_FIRST) {
            String labelLower = candidate.getLabel().toLowerCase(Locale.ROOT);
            if (lowerRemainder.startsWith(labelLower)) {
                int endIdx = candidate.getLabel().length();
                if (endIdx == remainderAfterStatus.length()
                        || !Character.isLetterOrDigit(remainderAfterStatus.charAt(endIdx))) {
                    matchedType = candidate;
                    remainderAfterType = remainderAfterStatus.substring(endIdx).trim();
                    break;
                }
            }
        }
        if (matchedType == null) {
            throw new DomStructureChangedException(
                    url, selector,
                    "Failed to parse validated ActionType from header",
                    rawHeader);
        }

        // 3. Parse 'from' and optional 'to' date/time values
        String from;
        String to = null;

        Matcher fromToMatcher = FROM_TO_PATTERN.matcher(remainderAfterType);
        if (fromToMatcher.find()) {
            from = cleanDateToken(fromToMatcher.group("from"));
            to = cleanDateToken(fromToMatcher.group("to"));
            if (to.isEmpty()) {
                throw new DomStructureChangedException(
                        url, selector, "Matched 'to' clause but end date value is empty", rawHeader);
            }
        } else {
            Matcher fromOnlyMatcher = FROM_ONLY_PATTERN.matcher(remainderAfterType);
            if (fromOnlyMatcher.find()) {
                from = cleanDateToken(fromOnlyMatcher.group("from"));
            } else {
                throw new DomStructureChangedException(
                        url, selector,
                        "Failed to parse 'from' date/time from action header",
                        rawHeader);
            }
        }

        if (from.isEmpty()) {
            throw new DomStructureChangedException(
                    url, selector, "Matched 'from' clause but start date value is empty", rawHeader);
        }

        return new ParsedStatusHeader(matchedStatus, matchedType, from, to);
    }

    /**
     * Parses a location string such as {@code "Armadale WA 6112"} or {@code "Mentone VIC 3194"}
     * into suburb, validated Australian state, and 4-digit postcode.
     */
    public static ParsedLocation parseLocation(String rawLocation, String url, String selector) {
        String normalized = normalizeInlineWhitespace(rawLocation);
        normalized = LOCATION_LABEL_PREFIX.matcher(normalized).replaceFirst("").trim();

        if (normalized.isEmpty()) {
            throw new DomStructureChangedException(
                    url, selector, "Location field is missing or blank", rawLocation);
        }

        Matcher matcher = LOCATION_PATTERN.matcher(normalized);
        if (!matcher.matches()) {
            throw new DomStructureChangedException(
                    url, selector,
                    "Location does not match expected '<Suburb> <STATE> <POSTCODE>' format",
                    rawLocation);
        }

        String suburb = matcher.group("suburb").replaceAll("[,\\s]+$", "").trim();
        String stateRaw = matcher.group("state");
        String postcode = matcher.group("postcode");

        if (suburb.isEmpty()) {
            throw new DomStructureChangedException(
                    url, selector, "Parsed suburb is empty", rawLocation);
        }

        AustralianState state;
        try {
            state = AustralianState.fromString(stateRaw);
        } catch (IllegalArgumentException ex) {
            throw new DomStructureChangedException(
                    url, selector, "Unrecognized Australian state code: '" + stateRaw + "'", rawLocation, ex);
        }

        return new ParsedLocation(suburb, state, postcode);
    }

    /**
     * Extracts and normalizes an 11-digit Australian Business Number (ABN),
     * stripping UI link text such as {@code "All actions for this ABN"} and labels like {@code "ABN:"}.
     */
    public static String parseAbn(String rawAbn, String url, String selector) {
        if (rawAbn == null || rawAbn.isBlank()) {
            throw new DomStructureChangedException(url, selector, "ABN field is missing or blank", rawAbn);
        }

        String cleaned = ABN_LINK_TEXT.matcher(rawAbn).replaceAll(" ");
        cleaned = ABN_LABEL_PREFIX.matcher(cleaned).replaceFirst("");
        cleaned = cleaned.replaceAll("[()\\[\\]|•·-]+", " ").trim();
        String compact = cleaned.replaceAll("\\s+", "");

        if (!ABN_ELEVEN_DIGITS.matcher(compact).matches()) {
            throw new DomStructureChangedException(
                    url, selector,
                    "Failed to parse 11-digit ABN after stripping UI text (got '" + compact + "')",
                    rawAbn);
        }

        return compact;
    }

    /**
     * Parses an optional ABN for the row pipeline.
     *
     * <p>Enforcement actions against individual workers legitimately carry no ABN (returning {@code ""}),
     * and the register occasionally contains minor digit typos (logged and preserved). However, if
     * non-blank text contains no digits at all after stripping UI link labels, that indicates DOM/selector
     * drift and throws {@link DomStructureChangedException}.</p>
     */
    public static String parseAbnOptional(String rawAbn, String url, String selector) {
        if (rawAbn == null || rawAbn.isBlank()) {
            return "";
        }
        String compact = normalizeAbnText(rawAbn);
        if (ABN_ELEVEN_DIGITS.matcher(compact).matches()) {
            return compact;
        }
        if (compact.isEmpty() || !CONTAINS_DIGIT.matcher(compact).matches()) {
            throw new DomStructureChangedException(
                    url, selector,
                    "ABN element contained non-numeric text after stripping UI labels (got '" + compact + "')",
                    rawAbn);
        }
        log.warn("ABN is not 11 digits after normalisation; preserving value '{}'.", compact);
        return compact;
    }

    /**
     * Lenient ABN normalisation without strict DOM-drift checks.
     *
     * @see #parseAbnOptional(String, String, String)
     * @see #parseAbn(String, String, String)
     */
    public static String parseAbnLenient(String rawAbn) {
        if (rawAbn == null || rawAbn.isBlank()) {
            return "";
        }
        String compact = normalizeAbnText(rawAbn);
        if (ABN_ELEVEN_DIGITS.matcher(compact).matches()) {
            return compact;
        }
        log.warn("ABN is not 11 digits after normalisation; preserving value '{}'.", compact);
        return compact;
    }

    private static String normalizeAbnText(String rawAbn) {
        String cleaned = ABN_LINK_TEXT.matcher(rawAbn).replaceAll(" ");
        cleaned = ABN_LABEL_PREFIX.matcher(cleaned).replaceFirst("");
        cleaned = cleaned.replaceAll("[`()\\[\\]|•·-]+", " ").trim();
        return cleaned.replaceAll("\\s+", "");
    }

    /**
     * Cleans and validates the business or person name.
     */
    public static String parseName(String rawName, String url, String selector) {
        String normalized = normalizeInlineWhitespace(rawName);
        normalized = NAME_LABEL_PREFIX.matcher(normalized).replaceFirst("").trim();
        if (normalized.isEmpty()) {
            throw new DomStructureChangedException(
                    url, selector, "Provider/person name is missing or blank", rawName);
        }
        return normalized;
    }

    /**
     * Cleans and validates the multi-line action description (action details, date of effect,
     * further info, registration groups).
     */
    public static String parseDescription(String rawDescription, String url, String selector) {
        if (rawDescription == null || rawDescription.isBlank()) {
            throw new DomStructureChangedException(
                    url, selector, "Action description is missing or blank", rawDescription);
        }
        String normalized = rawDescription
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("[ \\t]+\\n", "\n")
                .replaceAll("\\n[ \\t]+", "\n")
                .replaceAll("[ \\t]{2,}", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();

        if (normalized.isEmpty()) {
            throw new DomStructureChangedException(
                    url, selector, "Action description is empty after normalization", rawDescription);
        }
        return normalized;
    }

    private static String normalizeInlineWhitespace(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('\u00A0', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String cleanDateToken(String rawDate) {
        if (rawDate == null) {
            return "";
        }
        return normalizeInlineWhitespace(rawDate)
                .replaceAll("^[–—-]+", "")
                .replaceAll("[–—.,;\\s-]+$", "")
                .trim();
    }
}
