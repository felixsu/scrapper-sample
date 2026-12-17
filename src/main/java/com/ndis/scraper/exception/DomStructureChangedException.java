package com.ndis.scraper.exception;

/**
 * Thrown whenever the NDIS Commission webpage DOM structure, expected CSS selectors,
 * or text/enum formats deviate from the contract expected by the scraper.
 *
 * <p>The scraper fails fast with this exception rather than silently skipping rows or
 * emitting partial/corrupt JSON.</p>
 */
public class DomStructureChangedException extends RuntimeException {

    private final String url;
    private final String selector;
    private final String rawSnippet;

    public DomStructureChangedException(String url, String selector, String message) {
        this(url, selector, message, null, null);
    }

    public DomStructureChangedException(String url, String selector, String message, String rawSnippet) {
        this(url, selector, message, rawSnippet, null);
    }

    public DomStructureChangedException(
            String url,
            String selector,
            String message,
            String rawSnippet,
            Throwable cause) {
        super(formatMessage(url, selector, message, rawSnippet), cause);
        this.url = url;
        this.selector = selector;
        this.rawSnippet = rawSnippet;
    }

    private static String formatMessage(String url, String selector, String message, String rawSnippet) {
        StringBuilder sb = new StringBuilder();
        sb.append("DOM structure or format change detected")
                .append(" [url=").append(url == null ? "<unknown>" : url)
                .append(", selector=").append(selector == null ? "<none>" : selector)
                .append("]: ").append(message);
        if (rawSnippet != null && !rawSnippet.isBlank()) {
            String trimmed = rawSnippet.replaceAll("\\s+", " ").trim();
            if (trimmed.length() > 240) {
                trimmed = trimmed.substring(0, 240) + "...";
            }
            sb.append(" | snippet=\"").append(trimmed).append("\"");
        }
        return sb.toString();
    }

    public String getUrl() {
        return url;
    }

    public String getSelector() {
        return selector;
    }

    public String getRawSnippet() {
        return rawSnippet;
    }
}
