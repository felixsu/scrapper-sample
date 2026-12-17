package com.ndis.scraper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ndis.scraper.config.ScraperConfig;
import com.ndis.scraper.delivery.HttpOutputDelivery;
import com.ndis.scraper.delivery.JsonMapperFactory;
import com.ndis.scraper.delivery.LocalFileOutputDelivery;
import com.ndis.scraper.delivery.OutputDelivery;
import com.ndis.scraper.export.CsvActionSource;
import com.ndis.scraper.export.HttpNdisCsvExportClient;
import com.ndis.scraper.export.NdisCsvParser;
import com.ndis.scraper.model.EnforcementTypeFilter;
import com.ndis.scraper.model.ScrapeTask;
import com.ndis.scraper.model.StateFilter;
import com.ndis.scraper.model.StatusFilter;
import com.ndis.scraper.queue.InMemoryTaskQueue;
import com.ndis.scraper.queue.JsonFileTaskQueue;
import com.ndis.scraper.queue.TaskQueue;
import com.ndis.scraper.queue.TaskWorker;
import com.ndis.scraper.scraper.ActionSource;
import com.ndis.scraper.scraper.NdisComplianceScraper;
import com.ndis.scraper.scraper.WebDriverFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * CLI entrypoint for the NDIS Commission Compliance &amp; Enforcement Actions scraper.
 *
 * <p>Examples:
 * <pre>
 *   # Run using the included mock task queue (sample-tasks.json) in dry-run local mode:
 *   mvn exec:java -Dexec.args="--tasks sample-tasks.json"
 *
 *   # Run a single filtered lookup from CLI args:
 *   mvn exec:java -Dexec.args="--prov Care --state All --year All --ertype All --status All --headless false"
 *
 *   # Run and POST results to an HTTP endpoint:
 *   OUTPUT_ENDPOINT_URL=https://api.example.com/ndis/ingest mvn exec:java -Dexec.args="--tasks sample-tasks.json"
 * </pre>
 */
public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);
    private static final String DEFAULT_TASKS_FILE = "sample-tasks.json";

    public static void main(String[] args) throws Exception {
        CliOptions cli = parseArgs(args);
        if (cli.showHelp) {
            printUsage();
            return;
        }
        if (Boolean.parseBoolean(System.getenv().getOrDefault("NDIS_CSV_EXPORT", "false"))) {
            cli.csvExport = true;
        }

        ScraperConfig config = ScraperConfig.fromEnvironment();
        if (cli.headless != null) {
            config = config.withHeadless(cli.headless);
        }
        if (cli.endpointUrl != null) {
            config = config.withOutputEndpointUrl(cli.endpointUrl);
        }
        if (cli.outputDir != null) {
            config = config.withLocalOutputDirectory(Path.of(cli.outputDir));
        }
        if (cli.maxPages != null) {
            config = config.withMaxPages(cli.maxPages);
        }
        if (cli.printStdout) {
            config = config.withPrintJsonToStdout(true);
        }

        ObjectMapper objectMapper = JsonMapperFactory.create();
        TaskQueue taskQueue = buildTaskQueue(cli, objectMapper);
        OutputDelivery delivery = buildDelivery(config, objectMapper);

        try (ActionSource source = buildActionSource(cli, config)) {
            TaskWorker worker = new TaskWorker(taskQueue, source, delivery);
            TaskWorker.RunSummary summary = worker.processAll();
            if (summary.hasFailures()) {
                log.error("Run completed with {} failed task(s).", summary.failed());
                System.exit(1);
            }
        }
    }

    private static ActionSource buildActionSource(CliOptions cli, ScraperConfig config) {
        if (cli.csvExport) {
            String url = System.getenv("NDIS_CSV_URL");
            HttpNdisCsvExportClient client = (url == null || url.isBlank())
                    ? new HttpNdisCsvExportClient()
                    : new HttpNdisCsvExportClient(url, Duration.ofSeconds(120));
            return new CsvActionSource(client, new NdisCsvParser());
        }
        return new NdisComplianceScraper(config, new WebDriverFactory());
    }

    private static TaskQueue buildTaskQueue(CliOptions cli, ObjectMapper objectMapper) throws Exception {
        if (cli.hasAdHocTaskFlags()) {
            ScrapeTask task = new ScrapeTask(
                    cli.taskId,
                    cli.prov == null ? "" : cli.prov,
                    StateFilter.fromValue(cli.state),
                    cli.year == null ? "All" : cli.year,
                    EnforcementTypeFilter.fromValue(cli.ertype),
                    StatusFilter.fromValue(cli.status)
            );
            log.info("Loaded 1 ad-hoc task from CLI arguments (taskId='{}', mode={})",
                    task.taskId(), task.getMode());
            return new InMemoryTaskQueue(List.of(task));
        }

        Path tasksPath = Path.of(cli.tasksFile != null ? cli.tasksFile : DEFAULT_TASKS_FILE);
        log.info("Loading mock task queue from {}", tasksPath.toAbsolutePath());
        return new JsonFileTaskQueue(tasksPath, objectMapper);
    }

    private static OutputDelivery buildDelivery(ScraperConfig config, ObjectMapper objectMapper) {
        return config.outputEndpoint()
                .<OutputDelivery>map(url -> {
                    log.info("Using HTTP POST output delivery -> {}", url);
                    return new HttpOutputDelivery(url, objectMapper);
                })
                .orElseGet(() -> {
                    log.info("OUTPUT_ENDPOINT_URL not set; using dry-run local file delivery -> {}/<task>.json",
                            config.localOutputDirectory());
                    return new LocalFileOutputDelivery(
                            config.localOutputDirectory(), objectMapper, config.printJsonToStdout());
                });
    }

    private static CliOptions parseArgs(String[] args) {
        CliOptions cli = new CliOptions();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            String value = null;
            int eqIdx = arg.indexOf('=');
            if (eqIdx > 0) {
                value = arg.substring(eqIdx + 1);
                arg = arg.substring(0, eqIdx);
            }

            switch (arg) {
                case "-h", "--help" -> cli.showHelp = true;
                case "--tasks" -> cli.tasksFile = requireValue(arg, value, args, ++i, eqIdx > 0);
                case "--task-id" -> cli.taskId = requireValue(arg, value, args, ++i, eqIdx > 0);
                case "--prov" -> {
                    cli.provProvided = true;
                    cli.prov = requireValue(arg, value, args, ++i, eqIdx > 0);
                }
                case "--state" -> {
                    cli.stateProvided = true;
                    cli.state = requireValue(arg, value, args, ++i, eqIdx > 0);
                }
                case "--year" -> {
                    cli.yearProvided = true;
                    cli.year = requireValue(arg, value, args, ++i, eqIdx > 0);
                }
                case "--ertype" -> {
                    cli.ertypeProvided = true;
                    cli.ertype = requireValue(arg, value, args, ++i, eqIdx > 0);
                }
                case "--status" -> {
                    cli.statusProvided = true;
                    cli.status = requireValue(arg, value, args, ++i, eqIdx > 0);
                }
                case "--headless" -> cli.headless = Boolean.parseBoolean(
                        requireValue(arg, value, args, ++i, eqIdx > 0));
                case "--endpoint" -> cli.endpointUrl = requireValue(arg, value, args, ++i, eqIdx > 0);
                case "--output-dir" -> cli.outputDir = requireValue(arg, value, args, ++i, eqIdx > 0);
                case "--max-pages" -> cli.maxPages = Integer.parseInt(
                        requireValue(arg, value, args, ++i, eqIdx > 0));
                case "--print-stdout" -> cli.printStdout = true;
                // Undocumented switch: serves tasks from the bulk export instead of the browser.
                case "--csv" -> cli.csvExport = true;
                default -> throw new IllegalArgumentException("Unknown CLI argument: " + arg + " (use --help)");
            }

            if (eqIdx > 0 && !arg.equals("-h") && !arg.equals("--help")
                    && !arg.equals("--print-stdout") && !arg.equals("--csv")) {
                i--; // undo ++i since value was inline after '='
            }
        }
        return cli;
    }

    private static String requireValue(String flag, String inlineValue, String[] args, int nextIndex, boolean hadEquals) {
        if (hadEquals) {
            return inlineValue;
        }
        if (nextIndex >= args.length) {
            throw new IllegalArgumentException("Missing value for CLI flag: " + flag);
        }
        return args[nextIndex];
    }

    private static void printUsage() {
        System.out.println("""
                NDIS Commission Compliance & Enforcement Actions Scraper

                Usage:
                  java -cp ... com.ndis.scraper.Main [options]

                Task Input Options (choose either --tasks or ad-hoc task flags):
                  --tasks <file>        Path to JSON task queue file (default: sample-tasks.json)
                  --task-id <id>        Optional task ID for ad-hoc CLI task
                  --prov <value>        Provider name, 11-digit ABN, or empty "" for full scrape
                  --state <value>       All | ACT | NSW | NT | QLD | SA | TAS | VIC | WA
                  --year <value>        All | 2018..current year
                  --ertype <value>      All | er_banning_order | er_compliance_notice |
                                        er_enforceable_undertaking | er_refusal_to_re_register |
                                        er_revocation_of_registration | er_suspension_of_registration
                  --status <value>      All | In force | No longer in force

                Runtime & Output Options:
                  --headless <bool>     Run Chrome headless (default: true; env: SCRAPER_HEADLESS)
                  --endpoint <url>      HTTP POST target URL (env: OUTPUT_ENDPOINT_URL)
                  --output-dir <dir>    Local dry-run output directory (default: output)
                  --max-pages <n>       Optional max pages per task (0 = unlimited)
                  --print-stdout        Also print resulting JSON array to stdout in local mode
                  -h, --help            Show this help message
                """);
    }

    private static final class CliOptions {
        boolean showHelp;
        String tasksFile;
        String taskId;
        String prov;
        String state;
        String year;
        String ertype;
        String status;
        boolean provProvided;
        boolean stateProvided;
        boolean yearProvided;
        boolean ertypeProvided;
        boolean statusProvided;
        Boolean headless;
        String endpointUrl;
        String outputDir;
        Integer maxPages;
        boolean printStdout;
        boolean csvExport;

        boolean hasAdHocTaskFlags() {
            return provProvided || stateProvided || yearProvided || ertypeProvided || statusProvided;
        }
    }
}
