package com.ndis.scraper.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ndis.scraper.delivery.JsonMapperFactory;
import com.ndis.scraper.parser.ActionTextParser;
import com.ndis.scraper.parser.RawRowData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ComplianceActionSerializationTest {

    private final ObjectMapper mapper = JsonMapperFactory.create();

    @Test
    @DisplayName("Serializes ComplianceAction list to expected JSON schema with explicit nullable 'to'")
    void serializesToExpectedJsonSchema() throws Exception {
        ComplianceAction example1 = ActionTextParser.parseRow(
                new RawRowData(
                        "Stanmore Community Care Pty Ltd",
                        "In force Revocation of registration of registered NDIS provider - from 5pm 15 Dec 2026",
                        "84650241839 All actions for this ABN",
                        "Armadale WA 6112",
                        "Date of effect: 5pm 15 Dec 2026\nFurther information: Registration revoked."
                ),
                "https://www.ndiscommission.gov.au/compliance-and-enforcement-actions",
                ".view-row:nth-of-type(1)"
        );

        ComplianceAction example2 = ActionTextParser.parseRow(
                new RawRowData(
                        "BLOSSOM LIVING PTY LTD trading as Blossom Living Pty Ltd",
                        "No longer in force Compliance notice from 5pm 13 Oct 2026 - to 5pm 12 Nov 2026",
                        "94671759130 All actions for this ABN",
                        "Mentone VIC 3194",
                        "Date of effect: 5pm 13 Oct 2026 to 5pm 12 Nov 2026\nFurther information: Notice complied with."
                ),
                "https://www.ndiscommission.gov.au/compliance-and-enforcement-actions",
                ".view-row:nth-of-type(2)"
        );

        String json = mapper.writeValueAsString(List.of(example1, example2));
        JsonNode root = mapper.readTree(json);

        assertTrue(root.isArray());
        assertEquals(2, root.size());

        JsonNode first = root.get(0);
        assertEquals("84650241839", first.get("abn").asText());
        assertEquals("Stanmore Community Care Pty Ltd", first.get("name").asText());
        assertEquals("Revocation of registration", first.get("type").asText());
        assertEquals("In force", first.get("status").asText());
        assertEquals("5pm 15 Dec 2026", first.get("from").asText());
        assertTrue(first.has("to") && first.get("to").isNull());
        assertEquals("WA", first.get("locationState").asText());
        assertEquals("6112", first.get("locationPostcode").asText());
        assertEquals("Armadale", first.get("locationSuburb").asText());
        assertTrue(first.get("description").asText().contains("Registration revoked."));

        JsonNode second = root.get(1);
        assertEquals("94671759130", second.get("abn").asText());
        assertEquals("BLOSSOM LIVING PTY LTD trading as Blossom Living Pty Ltd", second.get("name").asText());
        assertEquals("Compliance notice", second.get("type").asText());
        assertEquals("No longer in force", second.get("status").asText());
        assertEquals("5pm 13 Oct 2026", second.get("from").asText());
        assertEquals("5pm 12 Nov 2026", second.get("to").asText());
        assertEquals("VIC", second.get("locationState").asText());
        assertEquals("3194", second.get("locationPostcode").asText());
        assertEquals("Mentone", second.get("locationSuburb").asText());
    }
}
