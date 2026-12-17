# NDIS Commission Compliance & Enforcement Actions Scraper

A Java 17 (Maven) IntelliJ IDEA project implementing a Selenium WebDriver + ChromeDriver scraper for the Australian NDIS Quality and Safeguards Commission [Compliance & Enforcement Actions](https://www.ndiscommission.gov.au/compliance-and-enforcement-actions) register.

## Features

- **3 Supported Scrape Modes** (inferred automatically from `prov`):
  1. **Full paginated scrape** (`prov: ""`) across all result pages
  2. **Lookup by ABN** (`prov: "84650241839"`)
  3. **Lookup by Name** (`prov: "Care"` or full provider/person name)
- **Zero-Setup ChromeDriver**: Uses Selenium 4's built-in **Selenium Manager** to automatically download and manage the matching ChromeDriver binary.
- **Task Queue Processing Loop**: Reads JSON task payloads (`prov`, `state`, `year`, `ertype`, `status`) from a pluggable `TaskQueue` (`JsonFileTaskQueue` included with `sample-tasks.json`, or single ad-hoc CLI tasks).
- **Strict DOM / Format Change Detection**: Explicitly waits for `.view-content`, iterates `.views-row`, distinguishes genuine Drupal empty-result pages (`.view-empty`) from broken layouts, and throws a descriptive `DomStructureChangedException` (with failing URL and CSS selector) rather than emitting partial or corrupt JSON.
- **Flexible Output Delivery**:
  - **HTTP POST mode**: POSTs the serialized JSON array via `java.net.http.HttpClient` when `OUTPUT_ENDPOINT_URL` (or `--endpoint`) is configured.
  - **Dry-run / Local mode**: Writes pretty-printed JSON to `output/<task>.json` (and optionally stdout with `--print-stdout`) when no endpoint URL is set.

## Prerequisites

- **Java 17+**
- **Maven 3.9+** (or IntelliJ IDEA's bundled Maven)
- **Google Chrome** installed locally (Selenium Manager resolves ChromeDriver automatically)

## Opening & Running in IntelliJ IDEA

1. Open IntelliJ IDEA and select **File → Open...**, then choose `pom.xml` (open as Maven project).
2. Wait for Maven dependencies to sync.
3. Run tests via the **Maven** tool window (`Lifecycle → test`) or right-click `src/test/java` → **Run All Tests**.
4. Run the scraper directly by creating an Application Run Configuration for `com.ndis.scraper.Main` with program arguments such as:
   ```text
   --tasks sample-tasks.json --headless false
   ```

## CLI Usage

### Run the unit and end-to-end test suite
```bash
mvn test
```

### Run using the included mock task queue (`sample-tasks.json`) in local dry-run mode
```bash
mvn exec:java -Dexec.args="--tasks sample-tasks.json"
```
Outputs are written to `output/<taskId>.json`.

### Run a single filtered lookup from CLI arguments
```bash
# Lookup by provider name (visible browser window)
mvn exec:java -Dexec.args="--prov Care --state All --year All --ertype All --status All --headless false --print-stdout"

# Lookup by ABN
mvn exec:java -Dexec.args="--prov 84650241839"

# Full weekly scrape across all pages
mvn exec:java -Dexec.args="--prov '' --state All --year All --ertype All --status All"
```

### POST results to an HTTP ingestion endpoint
```bash
export OUTPUT_ENDPOINT_URL="https://api.example.com/ndis/actions"
export SCRAPER_HEADLESS="true"
mvn exec:java -Dexec.args="--tasks sample-tasks.json"
```

### Environment Variables & CLI Flags

| Environment Variable | CLI Flag | Default | Description |
|---|---|---|---|
| `SCRAPER_HEADLESS` | `--headless <bool>` | `true` | Run Chrome in headless mode (`--headless=new`) |
| `OUTPUT_ENDPOINT_URL` | `--endpoint <url>` | *(unset)* | HTTP POST target URL; if unset, writes to `output/<task>.json` |
| `SCRAPER_OUTPUT_DIR` | `--output-dir <dir>` | `output` | Directory for dry-run local JSON files |
| `SCRAPER_MAX_PAGES` | `--max-pages <n>` | `0` | Optional pagination cap (`0` = unlimited) |
| `SCRAPER_PRINT_STDOUT` | `--print-stdout` | `false` | Also print JSON payload to stdout in local mode |
| `SCRAPER_WAIT_TIMEOUT_SEC` | — | `20` | Explicit `WebDriverWait` timeout for `.view-content` |
| `SCRAPER_PAGE_DELAY_MS` | — | `500` | Polite delay between paginated requests |

## Output JSON Schema

Each completed task produces a JSON array of objects:

```json
[
  {
    "abn": "84650241839",
    "name": "Stanmore Community Care Pty Ltd",
    "type": "Revocation of registration",
    "status": "In force",
    "from": "5pm 15 Dec 2026",
    "to": null,
    "locationState": "WA",
    "locationPostcode": "6112",
    "locationSuburb": "Armadale",
    "description": "Date of effect: 5pm 15 Dec 2026\nFurther information: ..."
  }
]
```

## Efficiency & Production Recommendations

1. **Direct HTTP + Jsoup vs. Selenium (with WAF caveat):**
   - Drupal Views listing pages are typically server-side rendered HTML, meaning a lightweight HTTP client + HTML parser (e.g., `java.net.http.HttpClient` + Jsoup) can be 10–30x faster and consume a fraction of the RAM/CPU of ChromeDriver.
   - *Important caveat:* `ndiscommission.gov.au` sits behind CDN/WAF edge protection (Akamai) that may reject or stall bare HTTP clients or non-Australian egress IPs. Keep Selenium/ChromeDriver as the browser-backed transport (ideally running from an AU region such as `ap-southeast-2`), or test whether a sanctioned HTTP client works reliably from your target network before switching.
2. **Incremental Diffing & Caching by ABN:**
   - For weekly full scrapes, persist a hash of each `(abn, type, status, from, to, description)` record (or query filtered by `year=<currentYear>` for daily delta runs) and only POST newly added or changed actions downstream.
   - Cache recent ABN lookups with a short TTL (e.g., 1–6 hours) so repeated on-demand lookups do not repeatedly hit the register.
3. **Retry with Exponential Backoff & Jitter:**
   - Wrap transient network failures (`TimeoutException`, HTTP 429/5xx on `OUTPUT_ENDPOINT_URL`) in a bounded retry policy (e.g., 3 attempts with exponential backoff + random jitter), while **never** retrying `DomStructureChangedException` (which indicates a schema/markup change requiring immediate alerting and investigation).
4. **Browser Session Reuse & Resource Hygiene:**
   - Reuse a single warm `ChromeDriver` instance across queued tasks (as `TaskWorker` does here) and recycle it periodically (e.g., every 100 pages) to prevent Chromium memory growth in long-running workers.
   - Block unnecessary assets (images, fonts, stylesheets) via Chrome preferences if running high-volume scrapes to reduce bandwidth and page load latency.
5. **Observability & Alerting on DOM Drift:**
   - Route `DomStructureChangedException` events to PagerDuty/Slack/CloudWatch Alarms including the failing URL, CSS selector, and HTML snippet so selector updates are caught immediately without corrupting downstream data.
