package com.fixforward.document.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.json.JsonMapper;

import com.fixforward.document.dto.DocumentExtractionConfirmationFields;
import com.fixforward.document.dto.DocumentExtractionConfirmationRequest;
import com.fixforward.document.dto.DocumentExtractionConfirmationResponse;
import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;
import com.fixforward.document.repository.DocumentRepository;

class DocumentExtractionConfirmationServiceTests {

    private static final String ORIGINAL_AI_JSON =
            "{\"documentId\":\"original-ai-result\",\"schemaVersion\":\"1\"}";

    private static final String ORIGINAL_OCR =
            "Original invoice OCR text must remain unchanged.";

    private DocumentRepository repository;
    private DocumentExtractionConfirmationService service;

    private UUID documentId;
    private UUID ownerId;
    private Document document;

    @BeforeEach
    void setUp() throws Exception {
        repository = mock(DocumentRepository.class);

        JsonMapper mapper = JsonMapper.builder().build();

        service = new DocumentExtractionConfirmationService(
                repository,
                new DocumentExtractionConfirmationValidator(),
                mapper);

        documentId = UUID.randomUUID();
        ownerId = UUID.randomUUID();

        document = createDocument();

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        when(repository.confirmExtractionIfAwaitingConfirmation(
                any(UUID.class),
                any(UUID.class),
                any(String.class),
                any(LocalDateTime.class),
                eq(ExtractionStatus.AWAITING_CONFIRMATION),
                eq(ExtractionStatus.CONFIRMED)))
                .thenReturn(1);
    }

    @Test
    void confirmsCustomerCorrectedInvoiceAndPersistsAtomically() {

        DocumentExtractionConfirmationFields fields = validFields(
                "Corrected Brand",
                "2026-11-30",
                "25000.00",
                "INR");

        DocumentExtractionConfirmationResponse response =
                service.confirmExtraction(
                        documentId,
                        ownerId,
                        new DocumentExtractionConfirmationRequest(fields));

        assertEquals(documentId, response.documentId());
        assertEquals(DocumentType.INVOICE, response.documentType());
        assertEquals(ExtractionStatus.CONFIRMED, response.extractionStatus());
        assertNotNull(response.confirmedAt());
        assertEquals("Corrected Brand", response.fields().brand());

        verify(repository).confirmExtractionIfAwaitingConfirmation(
                eq(documentId),
                eq(ownerId),
                any(String.class),
                any(LocalDateTime.class),
                eq(ExtractionStatus.AWAITING_CONFIRMATION),
                eq(ExtractionStatus.CONFIRMED));

        assertEquals(ORIGINAL_AI_JSON, document.getStructuredExtractionJson());
        assertEquals(ORIGINAL_OCR, document.getExtractedText());
    }

    @Test
    void confirmsWarrantyUsingCustomerCorrectedDates() {

        document.setDocumentType(DocumentType.WARRANTY);

        DocumentExtractionConfirmationFields fields = validFields(
                "Example Brand",
                null,
                null,
                null);

        DocumentExtractionConfirmationResponse response =
                service.confirmExtraction(
                        documentId,
                        ownerId,
                        new DocumentExtractionConfirmationRequest(fields));

        assertEquals(DocumentType.WARRANTY, response.documentType());
        assertEquals(ExtractionStatus.CONFIRMED, response.extractionStatus());
        verify(repository).confirmExtractionIfAwaitingConfirmation(
                eq(documentId),
                eq(ownerId),
                any(String.class),
                any(LocalDateTime.class),
                eq(ExtractionStatus.AWAITING_CONFIRMATION),
                eq(ExtractionStatus.CONFIRMED));
    }

    @Test
    void rejectsDocumentNotOwnedByCustomer() {

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.confirmExtraction(
                        documentId, ownerId,
                        new DocumentExtractionConfirmationRequest(validFields(
                                "Example Brand", null, null, null))));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());

        verify(repository, never()).confirmExtractionIfAwaitingConfirmation(
                any(UUID.class), any(UUID.class), any(String.class),
                any(LocalDateTime.class), any(ExtractionStatus.class),
                any(ExtractionStatus.class));
    }

    @Test
    void rejectsDocumentNotAwaitingConfirmation() {

        document.setExtractionStatus(ExtractionStatus.PROCESSING);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.confirmExtraction(
                        documentId, ownerId,
                        new DocumentExtractionConfirmationRequest(validFields(
                                "Example Brand", null, null, null))));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());

        verify(repository, never()).confirmExtractionIfAwaitingConfirmation(
                any(UUID.class), any(UUID.class), any(String.class),
                any(LocalDateTime.class), any(ExtractionStatus.class),
                any(ExtractionStatus.class));
    }

    @Test
    void rejectsAlreadyConfirmedDocument() {

        document.setExtractionStatus(ExtractionStatus.CONFIRMED);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.confirmExtraction(
                        documentId, ownerId,
                        new DocumentExtractionConfirmationRequest(validFields(
                                "Example Brand", null, null, null))));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verifyNoInteractionsAfterLookup();
    }

    @Test
    void rejectsMissingAiExtraction() {

        document.setStructuredExtractionJson(null);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.confirmExtraction(
                        documentId, ownerId,
                        new DocumentExtractionConfirmationRequest(validFields(
                                "Example Brand", null, null, null))));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());

        verify(repository, never()).confirmExtractionIfAwaitingConfirmation(
                any(UUID.class), any(UUID.class), any(String.class),
                any(LocalDateTime.class), any(ExtractionStatus.class),
                any(ExtractionStatus.class));
    }

    @Test
    void rejectsUnsupportedDocumentType() {

        document.setDocumentType(DocumentType.OTHER);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.confirmExtraction(
                        documentId, ownerId,
                        new DocumentExtractionConfirmationRequest(validFields(
                                "Example Brand", null, null, null))));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        verify(repository, never()).confirmExtractionIfAwaitingConfirmation(
                any(UUID.class), any(UUID.class), any(String.class),
                any(LocalDateTime.class), any(ExtractionStatus.class),
                any(ExtractionStatus.class));
    }

    @Test
    void rejectsInvalidCorrectedPurchaseDate() {

        DocumentExtractionConfirmationFields fields =
                validFields("Example Brand", "30-11-2026", null, null);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.confirmExtraction(
                        documentId, ownerId,
                        new DocumentExtractionConfirmationRequest(fields)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        verify(repository, never()).confirmExtractionIfAwaitingConfirmation(
                any(UUID.class), any(UUID.class), any(String.class),
                any(LocalDateTime.class), any(ExtractionStatus.class),
                any(ExtractionStatus.class));
    }

    @Test
    void concurrentOrRepeatedConfirmationLosingAtomicUpdateGetsConflict() {

        when(repository.confirmExtractionIfAwaitingConfirmation(
                any(UUID.class),
                any(UUID.class),
                any(String.class),
                any(LocalDateTime.class),
                eq(ExtractionStatus.AWAITING_CONFIRMATION),
                eq(ExtractionStatus.CONFIRMED)))
                .thenReturn(0);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.confirmExtraction(
                        documentId, ownerId,
                        new DocumentExtractionConfirmationRequest(validFields(
                                "Example Brand", null, null, null))));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        assertEquals(ORIGINAL_AI_JSON, document.getStructuredExtractionJson());
        assertEquals(ORIGINAL_OCR, document.getExtractedText());
    }

    @Test
    void customerApprovedJsonIsDistinctFromAiJson() {

        DocumentExtractionConfirmationFields fields =
                validFields("Customer Corrected Brand", null, null, null);

        service.confirmExtraction(
                documentId,
                ownerId,
                new DocumentExtractionConfirmationRequest(fields));

        verify(repository).confirmExtractionIfAwaitingConfirmation(
                eq(documentId),
                eq(ownerId),
                org.mockito.ArgumentMatchers.argThat(json ->
                        json != null
                                && json.contains("Customer Corrected Brand")
                                && !json.equals(ORIGINAL_AI_JSON)),
                any(LocalDateTime.class),
                eq(ExtractionStatus.AWAITING_CONFIRMATION),
                eq(ExtractionStatus.CONFIRMED));

        assertTrue(document.getStructuredExtractionJson().contains("original-ai-result"));
    }

    private Document createDocument() throws Exception {

        Document result = new Document();

        Field idField = Document.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(result, documentId);

        result.setOwnerId(ownerId);
        result.setDocumentType(DocumentType.INVOICE);
        result.setOriginalFileName("customer-invoice.pdf");
        result.setStorageKey("documents/" + ownerId + "/invoice");
        result.setContentType("application/pdf");
        result.setFileSize(2048L);
        result.setExtractionStatus(ExtractionStatus.AWAITING_CONFIRMATION);
        result.setExtractedText(ORIGINAL_OCR);
        result.setStructuredExtractionJson(ORIGINAL_AI_JSON);

        return result;
    }

    private DocumentExtractionConfirmationFields validFields(
            String brand,
            String purchaseDate,
            String purchasePrice,
            String currency) {

        return new DocumentExtractionConfirmationFields(
                brand,
                "Washing Machine",
                "WM-100",
                "SN-12345",
                purchaseDate,
                purchasePrice,
                currency,
                24,
                "2026-11-30",
                "2028-11-29",
                "Motor and electrical components",
                "Physical damage");
    }

    private void verifyNoInteractionsAfterLookup() {
        verify(repository, never()).confirmExtractionIfAwaitingConfirmation(
                any(UUID.class), any(UUID.class), any(String.class),
                any(LocalDateTime.class), any(ExtractionStatus.class),
                any(ExtractionStatus.class));
    }
}