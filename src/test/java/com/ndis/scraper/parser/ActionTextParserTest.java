package com.ndis.scraper.parser;

import com.ndis.scraper.exception.DomStructureChangedException;
import com.ndis.scraper.model.ActionStatus;
import com.ndis.scraper.model.ActionType;
import com.ndis.scraper.model.AustralianState;
import com.ndis.scraper.model.ComplianceAction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class ActionTextParserTest {

    private static final String TEST_URL =
            "https://www.ndiscommission.gov.au/compliance-and-enforcement-actions?prov=&state=All&year=All&ertype=All&status=All&sbmt=";

    @Test
    @DisplayName("Example 1: Stanmore Community Care Pty Ltd (Revocation of registration, from date only)")
    void parsesExample1StanmoreCommunityCare() {
        String description = """
                Date of effect: 5pm 15 Dec 2026
                Further information: Revocation of registration under section 73P of the NDIS Act 2013.
                Registration groups: Daily Personal Activities, Assistance with Travel/Transport Arrangements""";

        RawRowData raw = new RawRowData(
                "Stanmore Community Care Pty Ltd",
                "In force Revocation of registration of registered NDIS provider - from 5pm 15 Dec 2026",
                "ABN: 84650241839 All actions for this ABN",
                "Armadale WA 6112",
                description
        );

        ComplianceAction action = ActionTextParser.parseRow(raw, TEST_URL, ".view-content .view-row:nth-of-type(1)");

        assertEquals("84650241839", action.abn());
        assertEquals("Stanmore Community Care Pty Ltd", action.name());
        assertEquals(ActionType.REVOCATION_OF_REGISTRATION, action.type());
        assertEquals(ActionStatus.IN_FORCE, action.status());
        assertEquals("5pm 15 Dec 2026", action.from());
        assertNull(action.to(), "Revocation of registration should have a null 'to' date");
        assertEquals(AustralianState.WA, action.locationState());
        assertEquals("6112", action.locationPostcode());
        assertEquals("Armadale", action.locationSuburb());
        assertTrue(action.description().contains("Date of effect: 5pm 15 Dec 2026"));
        assertTrue(action.description().contains("Registration groups:"));
    }

    @Test
    @DisplayName("Example 2: BLOSSOM LIVING PTY LTD (Compliance notice, both from and to dates)")
    void parsesExample2BlossomLiving() {
        String description = """
                Date of effect: 5pm 13 Oct 2026 to 5pm 12 Nov 2026
                Further information: Compliance notice issued under section 73ZM of the NDIS Act 2013.
                Registration groups: Household Tasks, Community Nursing Care""";

        RawRowData raw = new RawRowData(
                "BLOSSOM LIVING PTY LTD trading as Blossom Living Pty Ltd",
                "No longer in force Compliance notice from 5pm 13 Oct 2026 - to 5pm 12 Nov 2026",
                "94671759130\nAll actions for this ABN",
                "Mentone VIC 3194",
                description
        );

        ComplianceAction action = ActionTextParser.parseRow(raw, TEST_URL, ".view-content .view-row:nth-of-type(2)");

        assertEquals("94671759130", action.abn());
        assertEquals("BLOSSOM LIVING PTY LTD trading as Blossom Living Pty Ltd", action.name());
        assertEquals(ActionType.COMPLIANCE_NOTICE, action.type());
        assertEquals(ActionStatus.NO_LONGER_IN_FORCE, action.status());
        assertEquals("5pm 13 Oct 2026", action.from());
        assertEquals("5pm 12 Nov 2026", action.to());
        assertEquals(AustralianState.VIC, action.locationState());
        assertEquals("3194", action.locationPostcode());
        assertEquals("Mentone", action.locationSuburb());
        assertTrue(action.description().contains("section 73ZM"));
    }

    @ParameterizedTest
    @CsvSource({
            "'In force Banning order - from 5pm 01 Jan 2026', IN_FORCE, BANNING_ORDER, '5pm 01 Jan 2026', ''",
            "'No longer in force Compliance notice from 5pm 13 Oct 2026 - to 5pm 12 Nov 2026', NO_LONGER_IN_FORCE, COMPLIANCE_NOTICE, '5pm 13 Oct 2026', '5pm 12 Nov 2026'",
            "'In force Enforceable undertaking from 10 Feb 2025 - to 10 Feb 2027', IN_FORCE, ENFORCEABLE_UNDERTAKING, '10 Feb 2025', '10 Feb 2027'",
            "'In force Refusal to re-register - from 5pm 20 Mar 2026', IN_FORCE, REFUSAL_TO_RE_REGISTER, '5pm 20 Mar 2026', ''",
            "'In force Revocation of registration of registered NDIS provider - from 5pm 15 Dec 2026', IN_FORCE, REVOCATION_OF_REGISTRATION, '5pm 15 Dec 2026', ''",
            "'No longer in force Suspension of registration of registered NDIS provider from 5pm 01 Jul 2025 – to 5pm 30 Jul 2025', NO_LONGER_IN_FORCE, SUSPENSION_OF_REGISTRATION, '5pm 01 Jul 2025', '5pm 30 Jul 2025'"
    })
    @DisplayName("Parses all six validated ActionType enums with optional 'to' date")
    void parsesAllActionTypes(
            String headerText,
            ActionStatus expectedStatus,
            ActionType expectedType,
            String expectedFrom,
            String expectedTo) {
        ParsedStatusHeader parsed = ActionTextParser.parseStatusHeader(headerText, TEST_URL, ".status-header");

        assertEquals(expectedStatus, parsed.status());
        assertEquals(expectedType, parsed.type());
        assertEquals(expectedFrom, parsed.from());
        if (expectedTo.isEmpty()) {
            assertNull(parsed.to());
        } else {
            assertEquals(expectedTo, parsed.to());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "'Armadale WA 6112', 'Armadale', WA, '6112'",
            "'Mentone VIC 3194', 'Mentone', VIC, '3194'",
            "'South Melbourne VIC 3205', 'South Melbourne', VIC, '3205'",
            "'Port Macquarie, NSW 2444', 'Port Macquarie', NSW, '2444'",
            "'Location: St Kilda East VIC 3183', 'St Kilda East', VIC, '3183'",
            "'O''Connor ACT 2602', 'O''Connor', ACT, '2602'"
    })
    @DisplayName("Splits Australian locations into suburb, state, and postcode")
    void parsesLocationVariations(
            String rawLocation,
            String expectedSuburb,
            AustralianState expectedState,
            String expectedPostcode) {
        ParsedLocation parsed = ActionTextParser.parseLocation(rawLocation, TEST_URL, ".location");

        assertEquals(expectedSuburb, parsed.suburb());
        assertEquals(expectedState, parsed.state());
        assertEquals(expectedPostcode, parsed.postcode());
    }

    @ParameterizedTest
    @CsvSource({
            "'84650241839 All actions for this ABN', '84650241839'",
            "'ABN: 84 650 241 839 (All actions for this ABN)', '84650241839'",
            "'94671759130', '94671759130'",
            "'ABN 94 671 759 130 - all actions for this abn', '94671759130'"
    })
    @DisplayName("Strips UI link text and normalizes 11-digit ABN")
    void parsesAndNormalizesAbn(String rawAbn, String expectedAbn) {
        assertEquals(expectedAbn, ActionTextParser.parseAbn(rawAbn, TEST_URL, ".abn"));
    }

    @Test
    @DisplayName("Throws DomStructureChangedException with URL and selector on unknown ActionType")
    void throwsOnUnknownActionType() {
        DomStructureChangedException ex = assertThrows(
                DomStructureChangedException.class,
                () -> ActionTextParser.parseStatusHeader(
                        "In force Warning letter - from 5pm 15 Dec 2026",
                        TEST_URL,
                        ".view-row .status-header")
        );

        assertEquals(TEST_URL, ex.getUrl());
        assertEquals(".view-row .status-header", ex.getSelector());
        assertTrue(ex.getMessage().contains(TEST_URL));
        assertTrue(ex.getMessage().contains(".view-row .status-header"));
    }

    @Test
    @DisplayName("Throws DomStructureChangedException on missing 'from' date")
    void throwsOnMissingFromDate() {
        assertThrows(
                DomStructureChangedException.class,
                () -> ActionTextParser.parseStatusHeader(
                        "In force Banning order effective immediately",
                        TEST_URL,
                        ".view-row .status-header")
        );
    }

    @Test
    @DisplayName("Throws DomStructureChangedException on invalid state code or missing postcode")
    void throwsOnMalformedLocation() {
        assertThrows(
                DomStructureChangedException.class,
                () -> ActionTextParser.parseLocation("Armadale XX 6112", TEST_URL, ".view-row .location")
        );
        assertThrows(
                DomStructureChangedException.class,
                () -> ActionTextParser.parseLocation("Armadale WA", TEST_URL, ".view-row .location")
        );
    }

    @Test
    @DisplayName("Throws DomStructureChangedException on malformed ABN")
    void throwsOnMalformedAbn() {
        assertThrows(
                DomStructureChangedException.class,
                () -> ActionTextParser.parseAbn("ABN: 12345 All actions for this ABN", TEST_URL, ".view-row .abn")
        );
    }

    @Test
    @DisplayName("Optional ABN parser accepts missing ABN for individual workers and strips stray backticks")
    void optionalAbnAllowsMissingAndNormalizesBacktick() {
        assertEquals("", ActionTextParser.parseAbnOptional(null, TEST_URL, ".provider__abn--number"));
        assertEquals("", ActionTextParser.parseAbnOptional("   ", TEST_URL, ".provider__abn--number"));
        assertEquals("73671742457",
                ActionTextParser.parseAbnOptional("73671742457`", TEST_URL, ".provider__abn--number"));
    }

    @Test
    @DisplayName("Optional ABN parser rejects completely non-numeric DOM drift with DomStructureChangedException")
    void optionalAbnRejectsNonNumericDomDrift() {
        DomStructureChangedException ex = assertThrows(
                DomStructureChangedException.class,
                () -> ActionTextParser.parseAbnOptional(
                        "Click here for details", TEST_URL, ".provider__abn--number")
        );
        assertEquals(TEST_URL, ex.getUrl());
        assertEquals(".provider__abn--number", ex.getSelector());
    }
}
