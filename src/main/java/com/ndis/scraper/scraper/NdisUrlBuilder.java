package com.ndis.scraper.scraper;

import com.ndis.scraper.model.ScrapeTask;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Builds properly encoded NDIS Commission search URLs from a {@link ScrapeTask}.
 *
 * <p>Format:
 * {@code https://www.ndiscommission.gov.au/compliance-and-enforcement-actions?prov=...&state=...&year=...&ertype=...&status=...&sbmt=}</p>
 */
public final class NdisUrlBuilder {

    private NdisUrlBuilder() {
    }

    public static String buildSearchUrl(String baseUrl, ScrapeTask task) {
        String cleanBase = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return cleanBase
                + "?prov=" + encode(task.prov())
                + "&state=" + encode(task.state().getQueryValue())
                + "&year=" + encode(task.year())
                + "&ertype=" + encode(task.ertype().getQueryValue())
                + "&status=" + encode(task.status().getQueryValue())
                + "&sbmt=";
    }

    private static String encode(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
