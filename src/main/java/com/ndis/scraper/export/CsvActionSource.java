package com.ndis.scraper.export;

import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;
import com.ndis.scraper.model.ComplianceAction;
import com.ndis.scraper.model.ScrapeTask;
import com.ndis.scraper.model.StateFilter;
import com.ndis.scraper.scraper.ActionSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * {@link ActionSource} backed by the NDIS Commission bulk CSV export instead of the
 * browser-driven HTML listing.
 *
 * <p>The export is downloaded and parsed once, then filtered in memory for every queued task.
 * This replaces hundreds of paginated page loads with a single request.</p>
 */
public class CsvActionSource implements ActionSource {

    private static final Logger log = LoggerFactory.getLogger(CsvActionSource.class);

    private static final Pattern DIGITS_ONLY = Pattern.compile("^\\d+$");

    private final NdisCsvExportClient client;
    private final NdisCsvParser parser;

    private volatile List<NdisCsvParser.ParsedRow> cache;

    public CsvActionSource(NdisCsvExportClient client, NdisCsvParser parser) {
        this.client = client;
        this.parser = parser;
    }

    public CsvActionSource() {
        this(new HttpNdisCsvExportClient(), new NdisCsvParser());
    }

    @Override
    public List<ComplianceAction> scrape(ScrapeTask task) {
        List<NdisCsvParser.ParsedRow> rows = load();
        List<ComplianceAction> matches = rows.stream()
                .filter(row -> matches(row, task))
                .map(NdisCsvParser.ParsedRow::action)
                .toList();

        log.info("Bulk export task '{}' matched {} of {} record(s).",
                task.taskId(), matches.size(), rows.size());
        return matches;
    }

    private List<NdisCsvParser.ParsedRow> load() {
        List<NdisCsvParser.ParsedRow> local = cache;
        if (local != null) {
            return local;
        }
        synchronized (this) {
            if (cache == null) {
                byte[] payload;
                try {
                    payload = client.download();
                } catch (IOException ex) {
                    throw new IllegalStateException("Failed to download the NDIS bulk export", ex);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while downloading the NDIS bulk export", ex);
                }
                cache = parser.parse(payload).rows();
            }
            return cache;
        }
    }

    private static boolean matches(NdisCsvParser.ParsedRow row, ScrapeTask task) {
        ComplianceAction action = row.action();

        if (!matchesProvider(action, task.prov())) {
            return false;
        }
        if (task.state() != StateFilter.ALL
                && !action.locationState().name().equals(task.state().getQueryValue())) {
            return false;
        }
        if (!"All".equals(task.year()) && !task.year().equals(row.effectiveYear())) {
            return false;
        }

        Optional<ActionType> type = task.ertype().toActionType();
        if (type.isPresent() && action.type() != type.get()) {
            return false;
        }

        Optional<ActionStatus> status = task.status().toActionStatus();
        return status.isEmpty() || action.status() == status.get();
    }

    private static boolean matchesProvider(ComplianceAction action, String prov) {
        if (prov == null || prov.isBlank()) {
            return true;
        }
        String compact = prov.trim().replaceAll("[\\s-]+", "");
        if (DIGITS_ONLY.matcher(compact).matches()) {
            return compact.equals(action.abn());
        }
        return action.name().toLowerCase(Locale.ROOT).contains(prov.trim().toLowerCase(Locale.ROOT));
    }
}
