package com.ndis.scraper.export;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * HTTP-backed {@link NdisCsvExportClient} that downloads the NDIS Commission bulk CSV export.
 */
public class HttpNdisCsvExportClient implements NdisCsvExportClient {

    private static final Logger log = LoggerFactory.getLogger(HttpNdisCsvExportClient.class);

    public static final String DEFAULT_EXPORT_URL =
            "https://www.ndiscommission.gov.au/about-us/compliance-and-enforcement/compliance-actions/search/download-csv";

    private static final String USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private final URI uri;
    private final Duration timeout;

    public HttpNdisCsvExportClient() {
        this(DEFAULT_EXPORT_URL, Duration.ofSeconds(120));
    }

    public HttpNdisCsvExportClient(String url, Duration timeout) {
        this.uri = URI.create(url);
        this.timeout = timeout;
    }

    @Override
    public String sourceUrl() {
        return uri.toString();
    }

    @Override
    public byte[] download() throws IOException, InterruptedException {
        log.info("Downloading NDIS bulk export from {}", uri);

        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30))
                .build();

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/csv,text/plain;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-AU,en;q=0.9")
                .GET()
                .build();

        HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        int status = response.statusCode();
        if (status != 200) {
            throw new IOException("Bulk export request to " + uri + " failed with HTTP " + status);
        }

        byte[] body = response.body();
        log.info("Downloaded {} byte(s) from the bulk export.", body.length);
        return body;
    }
}
