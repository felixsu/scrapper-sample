package com.ndis.scraper.scraper;

import com.ndis.scraper.exception.DomStructureChangedException;
import com.ndis.scraper.parser.RawRowData;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts raw text fields from a single NDIS Commission {@code .views-row} element.
 *
 * <p>Uses explicit CSS selectors tailored to the NDIS Commission Drupal Views listing
 * and fails strictly with {@link DomStructureChangedException} whenever an expected
 * field cannot be located.</p>
 */
public class NdisDomRowExtractor {

    private static final List<String> NAME_SELECTORS = List.of(
            ".provider__title",
            ".views-field-title .field-content",
            ".views-field-field-provider-name .field-content",
            "h2",
            "h3",
            ".card-title",
            ".views-field-title"
    );

    private static final List<String> STATUS_HEADER_SELECTORS = List.of(
            ".provider__status",
            ".views-field-field-action-status .field-content",
            ".views-field-nothing .field-content",
            ".action-status",
            ".enforcement-action-header",
            ".views-field-field-er-status",
            ".status-banner"
    );

    private static final List<String> ABN_SELECTORS = List.of(
            ".provider__abn--number",
            ".views-field-field-abn .field-content",
            ".views-field-field-provider-abn .field-content",
            ".views-field-abn .field-content",
            ".views-field-field-abn",
            ".abn"
    );

    /** Container that is only rendered when the row actually carries an ABN. */
    private static final String ABN_BLOCK_SELECTOR = ".provider__abn";

    private static final List<String> LOCATION_SELECTORS = List.of(
            ".provider__location",
            ".views-field-field-location .field-content",
            ".views-field-field-provider-location .field-content",
            ".views-field-location .field-content",
            ".views-field-field-location",
            ".location"
    );

    private static final List<String> DESCRIPTION_SELECTORS = List.of(
            ".provider__description",
            ".views-field-body .field-content",
            ".views-field-field-action-details .field-content",
            ".views-field-field-details .field-content",
            ".views-field-field-further-information .field-content",
            ".accordion-body",
            ".details-wrapper",
            ".action-details",
            ".views-field-body"
    );

    private static final Pattern STATUS_LINE_PATTERN = Pattern.compile(
            "(?im)^((?:No longer in force|In force)\\b.+?\\bfrom\\s+.+)$");
    private static final Pattern ABN_LINE_PATTERN = Pattern.compile(
            "(?im)^(?:ABN\\s*:?\\s*)?(\\d[\\d\\s]{9,14}\\d(?:\\s+All\\s+actions\\s+for\\s+this\\s+ABN)?)$");
    private static final Pattern LOCATION_LINE_PATTERN = Pattern.compile(
            "(?im)^(?:Location\\s*:?\\s*)?(.+?\\s+(?:NSW|VIC|QLD|TAS|SA|NT|WA|ACT)\\s+\\d{4})$");

    public RawRowData extract(WebElement rowElement, int rowIndex, String url) {
        String rowSelector = ".view-content .views-row:nth-of-type(" + (rowIndex + 1) + ")";
        String fullRowText = safeText(rowElement);
        if (fullRowText.isBlank()) {
            throw new DomStructureChangedException(url, rowSelector, "Row element contains no visible text");
        }

        String rawName = findFirstNonBlank(rowElement, NAME_SELECTORS);
        String rawStatusHeader = findFirstNonBlank(rowElement, STATUS_HEADER_SELECTORS);
        String rawAbn = findFirstNonBlank(rowElement, ABN_SELECTORS);
        String rawLocation = findFirstNonBlank(rowElement, LOCATION_SELECTORS);
        String rawDescription = collectDescription(rowElement);

        // Fallback to structured line extraction inside the same .views-row when Drupal renders
        // grouped fields under generic wrappers (e.g. accordion cards or rewritten Twig views).
        if (rawStatusHeader == null) {
            rawStatusHeader = extractLine(fullRowText, STATUS_LINE_PATTERN);
        }
        boolean hasAbnBlock = !rowElement.findElements(By.cssSelector(ABN_BLOCK_SELECTOR)).isEmpty();
        if (rawAbn == null && hasAbnBlock) {
            // Only fall back to free-text matching when the row renders an ABN block at all;
            // rows for individual workers carry no ABN and must not pick up stray digits.
            rawAbn = extractLine(fullRowText, ABN_LINE_PATTERN);
            if (rawAbn == null) {
                throw new DomStructureChangedException(
                        url, rowSelector + " -> " + ABN_SELECTORS,
                        "ABN container '" + ABN_BLOCK_SELECTOR + "' was rendered, but ABN text could not be extracted",
                        fullRowText);
            }
        }
        if (rawLocation == null) {
            rawLocation = extractLine(fullRowText, LOCATION_LINE_PATTERN);
        }

        if (rawName == null) {
            throw new DomStructureChangedException(
                    url, rowSelector + " -> " + NAME_SELECTORS,
                    "Could not locate provider/person name element inside .views-row",
                    fullRowText);
        }
        if (rawStatusHeader == null) {
            throw new DomStructureChangedException(
                    url, rowSelector + " -> " + STATUS_HEADER_SELECTORS,
                    "Could not locate status/type/date header inside .views-row",
                    fullRowText);
        }
        if (rawLocation == null) {
            throw new DomStructureChangedException(
                    url, rowSelector + " -> " + LOCATION_SELECTORS,
                    "Could not locate location field inside .views-row",
                    fullRowText);
        }
        if (rawDescription == null) {
            throw new DomStructureChangedException(
                    url, rowSelector + " -> " + DESCRIPTION_SELECTORS,
                    "Could not locate action description/details inside .views-row",
                    fullRowText);
        }

        // A null ABN is legitimate: enforcement actions against individual workers carry none.
        return new RawRowData(rawName, rawStatusHeader, rawAbn, rawLocation, rawDescription);
    }

    private String findFirstNonBlank(WebElement root, List<String> selectors) {
        for (String css : selectors) {
            List<WebElement> matches = root.findElements(By.cssSelector(css));
            for (WebElement el : matches) {
                String text = safeText(el);
                if (!text.isBlank()) {
                    return text;
                }
            }
        }
        return null;
    }

    private String collectDescription(WebElement rowElement) {
        List<String> parts = new ArrayList<>();
        for (String css : DESCRIPTION_SELECTORS) {
            List<WebElement> matches = rowElement.findElements(By.cssSelector(css));
            for (WebElement el : matches) {
                String text = safeText(el);
                if (!text.isBlank() && !parts.contains(text)) {
                    parts.add(text);
                }
            }
            if (!parts.isEmpty()) {
                return String.join("\n\n", parts);
            }
        }

        // Check for definition lists or detail sections commonly rendered in Drupal Views cards
        List<WebElement> detailBlocks = rowElement.findElements(
                By.cssSelector(".views-field-field-date-of-effect, .views-field-field-further-information, "
                        + ".views-field-field-registration-groups, dl, .field--name-body, details"));
        for (WebElement block : detailBlocks) {
            String text = safeText(block);
            if (!text.isBlank() && !parts.contains(text)) {
                parts.add(text);
            }
        }
        return parts.isEmpty() ? null : String.join("\n\n", parts);
    }

    private static String extractLine(String fullText, Pattern pattern) {
        Matcher matcher = pattern.matcher(fullText);
        if (matcher.find()) {
            return matcher.group(0).trim();
        }
        return null;
    }

    private static String safeText(WebElement element) {
        String text = element.getText();
        if (text != null && !text.isBlank()) {
            return text.trim();
        }
        String innerText = element.getDomProperty("textContent");
        return innerText == null ? "" : innerText.trim();
    }
}
