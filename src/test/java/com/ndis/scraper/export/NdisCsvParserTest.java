package com.ndis.scraper.export;

import com.ndis.scraper.exception.DomStructureChangedException;
import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;
import com.ndis.scraper.model.AustralianState;
import com.ndis.scraper.model.ComplianceAction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class NdisCsvParserTest {

    /** Pinned to the capture date so status derivation is deterministic. */
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-17T05:00:00Z"), ZoneId.of("Australia/Sydney"));

    private static NdisCsvParser.ParseResult result;

    @BeforeAll
    static void parseRealExportFixture() throws IOException {
        try (InputStream in = NdisCsvParserTest.class.getResourceAsStream("/ndis/real-export.csv")) {
            assertNotNull(in, "real-export.csv fixture must be on the test classpath");
            result = new NdisCsvParser(FIXED_CLOCK).parse(in.readAllBytes());
        }
    }

    private static Map<String, ComplianceAction> byName() {
        return result.rows().stream()
                .map(NdisCsvParser.ParsedRow::action)
                .collect(Collectors.toMap(ComplianceAction::name, Function.identity(), (a, b) -> a));
    }

    @Test
    @DisplayName("Parses the real export and skips only rows with no usable state")
    void parsesRealExportAndSkipsUnusableRows() {
        assertEquals(11, result.rows().size(), "13 fixture rows minus 2 with an empty state");
        assertEquals(2, result.skipped().size());
        assertTrue(result.skipped().stream().allMatch(s -> s.contains("no usable state")),
                "unexpected skip reasons: " + result.skipped());
    }

    @Test
    @DisplayName("Maps the target ABN record to the register's display format")
    void mapsTargetAbnRecord() {
        ComplianceAction action = byName().get("Stanmore Community Care Pty Ltd");
        assertNotNull(action);
        assertEquals("84650241839", action.abn());
        assertEquals(ActionType.REVOCATION_OF_REGISTRATION, action.type());
        assertEquals(ActionStatus.IN_FORCE, action.status());
        assertEquals("5pm 15 Dec 2026", action.from());
        assertNull(action.to());
        assertEquals(AustralianState.WA, action.locationState());
        assertEquals("6112", action.locationPostcode());
        assertEquals("Armadale", action.locationSuburb());
        assertTrue(action.description().startsWith("Stanmore Community Care Pty Ltd can no longer operate"));
        assertTrue(action.description().contains("Registration groups: 104 high intensity"));
    }

    @Test
    @DisplayName("Derives status from whether the end date has already passed")
    void derivesStatusFromEndDateColumn() {
        ComplianceAction inForce = byName().get("Stanmore Community Care Pty Ltd");
        ComplianceAction ended = byName().get("Helpalong PTY LTD");

        assertEquals(ActionStatus.IN_FORCE, inForce.status());
        assertNull(inForce.to());

        assertEquals(ActionStatus.NO_LONGER_IN_FORCE, ended.status());
        assertEquals("5pm 10 Dec 2026", ended.to());
    }

    @Test
    @DisplayName("A future end date keeps the action in force, matching the live listing")
    void futureEndDateStaysInForce() {
        String csv = "Type,\"Date effective from\",\"Date no longer in force\",Name,ABN,City,State,Postcode,"
                + "\"Provider Number\",\"Other relevant info\",\"Registration Groups\",\"Relevant information\"\n"
                + "\"ER - Banning Order\",\"07/12/2026 5pm\",\"07/12/2029 5pm\",\"AKECH, Omer\",,\"Blacktown\","
                + "NSW,2148,,,,\"Temporary banning order\"\n"
                + "\"ER - Banning Order\",\"07/12/2026 5pm\",\"07/12/2020 5pm\",\"Expired, Person\",,\"Blacktown\","
                + "NSW,2148,,,,\"Already expired\"\n";

        NdisCsvParser.ParseResult parsed =
                new NdisCsvParser(FIXED_CLOCK).parse(csv.getBytes(StandardCharsets.UTF_8));

        assertEquals(2, parsed.rows().size());
        ComplianceAction future = parsed.rows().get(0).action();
        ComplianceAction past = parsed.rows().get(1).action();

        assertEquals("AKECH, Omer", future.name());
        assertEquals(ActionStatus.IN_FORCE, future.status(), "a 2029 expiry must stay in force");
        assertEquals("5pm 7 Dec 2029", future.to());

        assertEquals("Expired, Person", past.name());
        assertEquals(ActionStatus.NO_LONGER_IN_FORCE, past.status());
    }

    @Test
    @DisplayName("Individual workers without an ABN are kept with an empty ABN")
    void keepsIndividualsWithoutAbn() {
        ComplianceAction action = byName().get("MTUNGWAZI, Chiedza");
        assertNotNull(action, "rows for individual workers must not be dropped");
        assertEquals("", action.abn());
        assertEquals(ActionType.BANNING_ORDER, action.type());
        assertEquals("Glen Waverley", action.locationSuburb());
    }

    @Test
    @DisplayName("Normalises export dates to the same format as the HTML listing")
    void normalisesExportDates() {
        assertEquals("5pm 15 Dec 2026", NdisCsvParser.formatDate("15/12/2026 5pm"));
        assertEquals("5pm 7 Dec 2026", NdisCsvParser.formatDate("07/12/2026 5pm"),
                "the register does not zero-pad the day");
        assertEquals("5:30pm 1 Jan 2026", NdisCsvParser.formatDate("01/01/2026 5:30pm"));
        assertEquals("19 Feb 2027", NdisCsvParser.formatDate("19/02/2027"));
        assertEquals("", NdisCsvParser.formatDate(""));
    }

    @Test
    @DisplayName("Tolerates source-data quirks: stray backticks, trailing spaces, N/A addresses")
    void toleratesSourceDataQuirks() {
        ComplianceAction backtick = byName().get("Wyncare Management Pty Ltd");
        assertNotNull(backtick);
        assertEquals("73671742457", backtick.abn(), "stray backtick must be stripped");

        ComplianceAction trailingSpace = byName().get("Feras El-Masri");
        assertNotNull(trailingSpace);
        assertEquals("54749776433", trailingSpace.abn(), "trailing whitespace must be trimmed");
        assertTrue(trailingSpace.description().contains("and ABN 23458011874"),
                "'Other relevant info' must be preserved in the description");

        ComplianceAction naAddress = byName().get("Daffyd John Knox");
        assertNull(naAddress, "rows with no state cannot satisfy the output schema");
    }

    @Test
    @DisplayName("Preserves provider numbers and registration groups in the description")
    void preservesProviderNumberAndGroups() {
        ComplianceAction action = byName().get("Refah Pty Ltd");
        assertNotNull(action);
        assertTrue(action.description().contains("Provider number: 4-LFIU075"));
        assertTrue(action.description().contains("Registration groups: 101 accommodation/tenancy assistance"));
    }

    @Test
    @DisplayName("Fails loudly with all missing required columns and custom source URL when layout changes")
    void failsOnMissingRequiredColumn() {
        byte[] csv = "Type,Name\nER - Banning order,Example Pty Ltd\n".getBytes(StandardCharsets.UTF_8);
        String customUrl = "https://example.test/custom-export.csv";
        DomStructureChangedException ex = assertThrows(
                DomStructureChangedException.class, () -> new NdisCsvParser().parse(csv, customUrl));
        assertEquals(customUrl, ex.getUrl());
        assertTrue(ex.getMessage().contains("Date effective from"), ex.getMessage());
        assertTrue(ex.getMessage().contains("State"), ex.getMessage());
        assertTrue(ex.getMessage().contains("Postcode"), ex.getMessage());
    }

    @Test
    @DisplayName("Parses cleanly when only the 8 required columns are present (optional description columns absent)")
    void parsesWithoutOptionalColumns() {
        String csv = "Type,\"Date effective from\",\"Date no longer in force\",Name,ABN,City,State,Postcode\n"
                + "\"ER - Banning order\",\"15/12/2026 5pm\",,\"Minimal Provider Pty Ltd\",84650241839,Armadale,WA,6112\n";
        NdisCsvParser.ParseResult parsed =
                new NdisCsvParser(FIXED_CLOCK).parse(csv.getBytes(StandardCharsets.UTF_8));

        assertEquals(1, parsed.rows().size());
        ComplianceAction action = parsed.rows().get(0).action();
        assertEquals("Minimal Provider Pty Ltd", action.name());
        assertEquals("84650241839", action.abn());
        assertEquals("", action.description());
    }

    @Test
    @DisplayName("Handles impossible calendar dates and out-of-range 12-hour times without throwing")
    void handlesInvalidCalendarDatesGracefully() {
        String csv = "Type,\"Date effective from\",\"Date no longer in force\",Name,ABN,City,State,Postcode\n"
                + "\"ER - Banning order\",\"15/12/2026 5pm\",\"31/02/2026 5pm\",\"Bad Date Provider\",84650241839,Armadale,WA,6112\n"
                + "\"ER - Banning order\",\"15/12/2026 5pm\",\"10/12/2026 13pm\",\"Bad Hour Provider\",84650241839,Armadale,WA,6112\n";
        NdisCsvParser.ParseResult parsed =
                new NdisCsvParser(FIXED_CLOCK).parse(csv.getBytes(StandardCharsets.UTF_8));

        assertEquals(2, parsed.rows().size());
        assertEquals(ActionStatus.IN_FORCE, parsed.rows().get(0).action().status());
        assertEquals(ActionStatus.IN_FORCE, parsed.rows().get(1).action().status());
    }

    @Test
    @DisplayName("Exposes the effective year used for year filtering")
    void exposesEffectiveYear() {
        List<NdisCsvParser.ParsedRow> rows = result.rows();
        NdisCsvParser.ParsedRow stanmore = rows.stream()
                .filter(r -> "Stanmore Community Care Pty Ltd".equals(r.action().name()))
                .findFirst()
                .orElseThrow();
        assertEquals("2026", stanmore.effectiveYear());

        NdisCsvParser.ParsedRow refah = rows.stream()
                .filter(r -> "Refah Pty Ltd".equals(r.action().name()))
                .findFirst()
                .orElseThrow();
        assertEquals("2027", refah.effectiveYear());
    }
}
