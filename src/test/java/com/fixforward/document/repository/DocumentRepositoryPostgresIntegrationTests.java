package com.fixforward.document.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fixforward.document.enums.ExtractionStatus;

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class DocumentRepositoryPostgresIntegrationTests {

    private static final String OCR_TEXT =
            "Original OCR text - synthetic integration test";

    private static final String AI_EXTRACTION_JSON =
            """
            {"brand":{"value":"Original AI Brand","confidence":0.91}}
            """;

    private static final String CONFIRMED_JSON =
            """
            {"brand":"Customer Corrected Brand","modelNumber":"MODEL-123"}
            """;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void confirmsAwaitingDocumentAndPreservesOriginalExtractionData() {
        UUID ownerId = UUID.randomUUID();
        UUID documentId = insertDocument(
                ownerId,
                "AWAITING_CONFIRMATION"
        );

        LocalDateTime confirmedAt =
                LocalDateTime.of(2026, 12, 3, 10, 15, 30);

        int updatedRows = confirm(
                documentId,
                ownerId,
                CONFIRMED_JSON,
                confirmedAt
        );

        assertEquals(1, updatedRows);

        Map<String, Object> row = loadDocument(documentId);

        assertEquals("CONFIRMED", row.get("extraction_status"));
        assertEquals(CONFIRMED_JSON, row.get("confirmed_extraction_json"));
        assertNotNull(row.get("confirmed_at"));
        assertEquals(confirmedAt, ((Timestamp) row.get("updated_at")).toLocalDateTime());
        assertEquals(confirmedAt, ((Timestamp) row.get("updated_at")).toLocalDateTime());

        // Customer confirmation must not overwrite the source evidence.
        assertEquals(OCR_TEXT, row.get("extracted_text"));
        assertEquals(
                AI_EXTRACTION_JSON,
                row.get("structured_extraction_json")
        );
    }

    @Test
    void rejectsRepeatConfirmation() {
        UUID ownerId = UUID.randomUUID();
        UUID documentId = insertDocument(
                ownerId,
                "AWAITING_CONFIRMATION"
        );

        LocalDateTime confirmedAt =
                LocalDateTime.of(2026, 12, 3, 10, 20, 0);

        int firstUpdate = confirm(
                documentId,
                ownerId,
                CONFIRMED_JSON,
                confirmedAt
        );

        int secondUpdate = confirm(
                documentId,
                ownerId,
                CONFIRMED_JSON,
                confirmedAt.plusMinutes(1)
        );

        assertEquals(1, firstUpdate);
        assertEquals(0, secondUpdate);

        Map<String, Object> row = loadDocument(documentId);

        assertEquals("CONFIRMED", row.get("extraction_status"));
        assertEquals(CONFIRMED_JSON, row.get("confirmed_extraction_json"));
    }

    @Test
    void rejectsConfirmationFromWrongOwner() {
        UUID actualOwnerId = UUID.randomUUID();
        UUID differentOwnerId = UUID.randomUUID();

        UUID documentId = insertDocument(
                actualOwnerId,
                "AWAITING_CONFIRMATION"
        );

        int updatedRows = confirm(
                documentId,
                differentOwnerId,
                CONFIRMED_JSON,
                LocalDateTime.of(2026, 12, 3, 10, 25, 0)
        );

        assertEquals(0, updatedRows);

        Map<String, Object> row = loadDocument(documentId);

        assertEquals(
                "AWAITING_CONFIRMATION",
                row.get("extraction_status")
        );
        assertNull(row.get("confirmed_extraction_json"));
        assertNull(row.get("confirmed_at"));
    }

    @Test
    void rejectsDocumentThatIsNotAwaitingConfirmation() {
        UUID ownerId = UUID.randomUUID();
        UUID documentId = insertDocument(ownerId, "PROCESSING");

        int updatedRows = confirm(
                documentId,
                ownerId,
                CONFIRMED_JSON,
                LocalDateTime.of(2026, 12, 3, 10, 30, 0)
        );

        assertEquals(0, updatedRows);

        Map<String, Object> row = loadDocument(documentId);

        assertEquals("PROCESSING", row.get("extraction_status"));
        assertNull(row.get("confirmed_extraction_json"));
        assertNull(row.get("confirmed_at"));
    }

    private int confirm(
            UUID documentId,
            UUID ownerId,
            String confirmedJson,
            LocalDateTime confirmedAt) {

        return documentRepository.confirmExtractionIfAwaitingConfirmation(
                documentId,
                ownerId,
                confirmedJson,
                confirmedAt,
                ExtractionStatus.AWAITING_CONFIRMATION,
                ExtractionStatus.CONFIRMED
        );
    }

    private UUID insertDocument(
            UUID ownerId,
            String extractionStatus) {

        UUID documentId = UUID.randomUUID();

        jdbcTemplate.update(
                """
                INSERT INTO documents (
                    id,
                    owner_id,
                    product_id,
                    document_type,
                    original_file_name,
                    storage_key,
                    content_type,
                    file_size,
                    upload_status,
                    ocr_status,
                    extraction_status,
                    extracted_text,
                    structured_extraction_json,
                    created_at,
                    updated_at
                )
                VALUES (
                    ?, ?, NULL, 'INVOICE', ?, ?,
                    'application/pdf', 128,
                    'COMPLETED', 'COMPLETED', ?, ?, ?,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                )
                """,
                documentId,
                ownerId,
                "integration-" + documentId + ".pdf",
                "integration/" + documentId,
                extractionStatus,
                OCR_TEXT,
                AI_EXTRACTION_JSON
        );

        return documentId;
    }

    private Map<String, Object> loadDocument(UUID documentId) {
        return jdbcTemplate.queryForMap(
                """
                SELECT
                    extraction_status,
                    confirmed_extraction_json,
                    confirmed_at,
                    updated_at,
                    extracted_text,
                    structured_extraction_json
                FROM documents
                WHERE id = ?
                """,
                documentId
        );
    }
}