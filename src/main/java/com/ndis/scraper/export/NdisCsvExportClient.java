package com.ndis.scraper.export;

import java.io.IOException;

/**
 * Fetches the raw bytes of the NDIS Commission bulk enforcement-action export.
 */
public interface NdisCsvExportClient {

    /**
     * Downloads the complete export payload.
     *
     * @throws IOException if the export cannot be retrieved
     * @throws InterruptedException if the download is interrupted
     */
    byte[] download() throws IOException, InterruptedException;

    /**
     * The URL or source identifier of this export, used for diagnostic error reporting.
     */
    default String sourceUrl() {
        return HttpNdisCsvExportClient.DEFAULT_EXPORT_URL;
    }
}
