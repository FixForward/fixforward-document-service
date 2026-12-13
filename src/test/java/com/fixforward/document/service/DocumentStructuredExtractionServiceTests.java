package com.fixforward.document.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.json.JsonMapper;

import com.fixforward.document.client.AiDocumentExtractionClient;
import com.fixforward.document.dto.DocumentStructuredExtractionResponse;
import com.fixforward.document.dto.ai.AiDocumentExtractionFields;
import com.fixforward.document.dto.ai.AiDocumentExtractionRequest;
import com.fixforward.document.dto.ai.AiDocumentExtractionResponse;
import com.fixforward.document.dto.ai.AiExtractedIntegerField;
import com.fixforward.document.dto.ai.AiExtractedTextField;
import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;
import com.fixforward.document.enums.OcrStatus;
import com.fixforward.document.enums.UploadStatus;
import com.fixforward.document.repository.DocumentRepository;

class DocumentStructuredExtractionServiceTests {
    private static final String SOURCE = "Brand: Example Brand\n"
            + "Product: Washing Machine\n"
            + "Purchase Date: 2026-11-30\n"
            + "Invoice Amount: INR 25000\n"
            + "Currency: INR\n"
            + "Warranty: 24 Months\n"
            + "Coverage Start Date: 2026-11-30\n"
            + "Coverage End Date: 2028-11-29\n"
            + "Coverage: Motor and electrical components\n"
            + "Exclusions: Physical damage";

    private DocumentRepository repository;
    private AiDocumentExtractionClient aiClient;
    private DocumentStructuredExtractionService service;
    private JsonMapper jsonMapper;
    private UUID documentId;
    private UUID ownerId;
    private Document document;

    @BeforeEach
    void setUp() throws Exception {
        repository = mock(DocumentRepository.class);
        aiClient = mock(AiDocumentExtractionClient.class);
        jsonMapper = JsonMapper.builder().build();
        service = new DocumentStructuredExtractionService(
                repository, aiClient, new AiDocumentExtractionResponseValidator(), jsonMapper);
        documentId = UUID.randomUUID();
        ownerId = UUID.randomUUID();
        document = createDocument(DocumentType.INVOICE);
        when(repository.findByIdAndOwnerId(documentId, ownerId)).thenReturn(Optional.of(document));
        when(repository.save(any(Document.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void invoiceExtractionPersistsAsAwaitingConfirmation() {
        when(aiClient.extract(any(AiDocumentExtractionRequest.class))).thenReturn(validResponse(DocumentType.INVOICE));

        DocumentStructuredExtractionResponse response = service.extractStructured(documentId, ownerId);

        assertEquals(documentId, response.documentId());
        assertEquals(DocumentType.INVOICE, response.documentType());
        assertEquals(ExtractionStatus.AWAITING_CONFIRMATION, response.extractionStatus());
        assertEquals("1", response.schemaVersion());
        assertEquals("Example Brand", response.fields().brand().value());
        assertEquals(SOURCE, document.getExtractedText());
        assertNotNull(document.getStructuredExtractionJson());
        assertTrue(document.getStructuredExtractionJson().contains("Example Brand"));
        assertEquals(ExtractionStatus.AWAITING_CONFIRMATION, document.getExtractionStatus());
        verify(aiClient).extract(any(AiDocumentExtractionRequest.class));
    }

    @Test
    void warrantyExtractionUsesWarrantyType() {
        document.setDocumentType(DocumentType.WARRANTY);
        when(aiClient.extract(any(AiDocumentExtractionRequest.class))).thenReturn(validResponse(DocumentType.WARRANTY));

        DocumentStructuredExtractionResponse response = service.extractStructured(documentId, ownerId);

        assertEquals(DocumentType.WARRANTY, response.documentType());
        assertEquals(ExtractionStatus.AWAITING_CONFIRMATION, response.extractionStatus());
        verify(aiClient).extract(any(AiDocumentExtractionRequest.class));
    }

    @Test
    void extractionTextOverOneMiBIsRejectedBeforeAiCall() {
        document.setExtractedText("x".repeat(1_048_577));
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, exception.getStatusCode());
        verifyNoInteractions(aiClient);
    }

    @Test
    void callerCorrelationIdIsForwardedToAiClient() {
        String correlationId = "trace-123";
        when(aiClient.extract(any(AiDocumentExtractionRequest.class), org.mockito.ArgumentMatchers.eq(correlationId)))
                .thenReturn(validResponse(DocumentType.INVOICE));

        service.extractStructured(documentId, ownerId, correlationId);

        verify(aiClient).extract(any(AiDocumentExtractionRequest.class),
                org.mockito.ArgumentMatchers.eq(correlationId));
    }

    @Test
    void differentOwnerIsRejectedBeforeAiCall() {
        when(repository.findByIdAndOwnerId(documentId, ownerId)).thenReturn(Optional.empty());
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(aiClient);
    }

    @Test
    void unsupportedDocumentTypeIsRejectedBeforeAiCall() {
        document.setDocumentType(DocumentType.OTHER);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verifyNoInteractions(aiClient);
    }

    @Test
    void incompleteUploadIsRejectedBeforeAiCall() {
        document.setUploadStatus(UploadStatus.PENDING);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verifyNoInteractions(aiClient);
    }

    @Test
    void incompleteOcrIsRejectedBeforeAiCall() {
        document.setOcrStatus(OcrStatus.NOT_STARTED);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verifyNoInteractions(aiClient);
    }

    @Test
    void blankOcrTextIsRejectedBeforeAiCall() {
        document.setExtractedText(" ");
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verifyNoInteractions(aiClient);
    }

    @Test
    void processingDocumentCannotBeSubmittedTwice() {
        document.setExtractionStatus(ExtractionStatus.PROCESSING);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verifyNoInteractions(aiClient);
    }

    @Test
    void mismatchedAiDocumentIdIsRejectedAndMarkedFailed() {
        when(aiClient.extract(any(AiDocumentExtractionRequest.class))).thenReturn(
                new AiDocumentExtractionResponse(UUID.randomUUID(), DocumentType.INVOICE, "1", validFields()));
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatusCode());
        assertEquals(ExtractionStatus.FAILED, document.getExtractionStatus());
        assertEquals(null, document.getStructuredExtractionJson());
    }

    @Test
    void ungroundedEvidenceIsRejectedAndNotPersisted() {
        AiDocumentExtractionFields fields = new AiDocumentExtractionFields(
                new AiExtractedTextField("Fabricated", new BigDecimal("0.9"), "Brand: Not In Source"),
                null, null, null, null, null, null, null, null, null, null, null);
        when(aiClient.extract(any(AiDocumentExtractionRequest.class))).thenReturn(
                new AiDocumentExtractionResponse(documentId, DocumentType.INVOICE, "1", fields));
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatusCode());
        assertEquals(ExtractionStatus.FAILED, document.getExtractionStatus());
        assertEquals(null, document.getStructuredExtractionJson());
        assertEquals(SOURCE, document.getExtractedText());
    }

    @Test
    void aiUnavailableMarksFailedWithoutLosingOcrText() {
        when(aiClient.extract(any(AiDocumentExtractionRequest.class))).thenThrow(
                new AiServiceCallException(HttpStatus.SERVICE_UNAVAILABLE, "AI unavailable"));
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatusCode());
        assertEquals(ExtractionStatus.FAILED, document.getExtractionStatus());
        assertEquals(SOURCE, document.getExtractedText());
    }

    @Test
    void cachedAwaitingConfirmationResultAvoidsAnotherAiCall() throws Exception {
        document.setStructuredExtractionJson(jsonMapper.writeValueAsString(validResponse(DocumentType.INVOICE)));
        document.setExtractionStatus(ExtractionStatus.AWAITING_CONFIRMATION);
        DocumentStructuredExtractionResponse response = service.extractStructured(documentId, ownerId);
        assertEquals(ExtractionStatus.AWAITING_CONFIRMATION, response.extractionStatus());
        assertEquals("Example Brand", response.fields().brand().value());
        verify(aiClient, never()).extract(any(AiDocumentExtractionRequest.class));
    }


    @Test
    void confirmedExtractionCannotBeRegenerated() {
        document.setExtractionStatus(ExtractionStatus.CONFIRMED);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.extractStructured(documentId, ownerId));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verifyNoInteractions(aiClient);
    }

    private Document createDocument(DocumentType type) throws Exception {
        Document result = new Document();
        Field idField = Document.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(result, documentId);
        result.setOwnerId(ownerId);
        result.setDocumentType(type);
        result.setOriginalFileName("test-document.pdf");
        result.setStorageKey("documents/" + ownerId + "/test");
        result.setContentType("application/pdf");
        result.setFileSize(1024L);
        result.setUploadStatus(UploadStatus.COMPLETED);
        result.setOcrStatus(OcrStatus.COMPLETED);
        result.setExtractionStatus(ExtractionStatus.NOT_STARTED);
        result.setExtractedText(SOURCE);
        return result;
    }

    private AiDocumentExtractionResponse validResponse(DocumentType type) {
        return new AiDocumentExtractionResponse(documentId, type, "1", validFields());
    }

    private AiDocumentExtractionFields validFields() {
        return new AiDocumentExtractionFields(
                new AiExtractedTextField("Example Brand", new BigDecimal("0.98"), "Brand: Example Brand"),
                new AiExtractedTextField("Washing Machine", new BigDecimal("0.96"), "Product: Washing Machine"),
                null, null,
                new AiExtractedTextField("2026-11-30", new BigDecimal("0.99"), "Purchase Date: 2026-11-30"),
                new AiExtractedTextField("25000.00", new BigDecimal("0.97"), "Invoice Amount: INR 25000"),
                new AiExtractedTextField("INR", new BigDecimal("0.97"), "Currency: INR"),
                new AiExtractedIntegerField(24, new BigDecimal("0.95"), "Warranty: 24 Months"),
                new AiExtractedTextField("2026-11-30", new BigDecimal("0.9"), "Coverage Start Date: 2026-11-30"),
                new AiExtractedTextField("2028-11-29", new BigDecimal("0.9"), "Coverage End Date: 2028-11-29"),
                new AiExtractedTextField("Motor and electrical components", new BigDecimal("0.9"),
                        "Coverage: Motor and electrical components"),
                new AiExtractedTextField("Physical damage", new BigDecimal("0.9"), "Exclusions: Physical damage"));
    }
}
