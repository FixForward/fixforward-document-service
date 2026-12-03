package com.fixforward.document.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.controller.WarrantyTextExtractionController;
import com.fixforward.document.dto.WarrantyTextExtractionResponse;
import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.OcrStatus;
import com.fixforward.document.enums.UploadStatus;
import com.fixforward.document.repository.DocumentRepository;

class WarrantyTextExtractionTest {

    private DocumentRepository repository;
    private DocumentStorageService storage;
    private TesseractOcrService ocr;

    private InvoiceTextExtractionService sharedExtractionService;
    private WarrantyTextExtractionService warrantyService;

    private UUID documentId;
    private UUID ownerId;

    private Document document;

    @BeforeEach
    void setUp() throws Exception {

        repository = mock(DocumentRepository.class);
        storage = mock(DocumentStorageService.class);
        ocr = mock(TesseractOcrService.class);

        sharedExtractionService = new InvoiceTextExtractionService(
                repository,
                storage,
                ocr,
                "200"
        );

        warrantyService = new WarrantyTextExtractionService(
                sharedExtractionService
        );

        documentId = UUID.randomUUID();
        ownerId = UUID.randomUUID();

        document = createDocument(DocumentType.WARRANTY);

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        when(repository.save(any(Document.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void extractsAndPersistsWarrantyText() throws Exception {

        String warrantyText =
                "FIXFORWARD WARRANTY CERTIFICATE. Warranty Duration: 24 Months.";

        when(storage.download(document.getStorageKey()))
                .thenReturn(new ByteArrayInputStream(
                        warrantyText.getBytes(StandardCharsets.UTF_8)
                ));

        WarrantyTextExtractionResponse response =
                warrantyService.extractWarrantyInformation(
                        documentId,
                        ownerId
                );

        assertEquals(documentId, response.documentId());
        assertEquals(DocumentType.WARRANTY, response.documentType());
        assertEquals("warranty.txt", response.originalFileName());
        assertEquals(OcrStatus.COMPLETED, response.ocrStatus());
        assertEquals(warrantyText, response.warrantyText());

        assertEquals(warrantyText, document.getExtractedText());
        assertEquals(OcrStatus.COMPLETED, document.getOcrStatus());

        verify(storage).download(document.getStorageKey());
        verify(repository, times(2)).save(document);
    }

    @Test
    void rejectsInvoiceDocumentForWarrantyExtraction() throws Exception {

        document.setDocumentType(DocumentType.INVOICE);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> warrantyService.extractWarrantyInformation(
                        documentId,
                        ownerId
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(storage, never()).download(any(String.class));
    }

    @Test
    void rejectsAccessFromDifferentOwner() {

        UUID differentOwner = UUID.randomUUID();

        when(repository.findByIdAndOwnerId(documentId, differentOwner))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> warrantyService.extractWarrantyInformation(
                        documentId,
                        differentOwner
                )
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(storage, never()).download(any(String.class));
    }

    @Test
    void returnsCachedWarrantyTextWithoutReprocessing() {

        document.setOcrStatus(OcrStatus.COMPLETED);
        document.setExtractedText("Previously extracted warranty information");

        WarrantyTextExtractionResponse response =
                warrantyService.extractWarrantyInformation(
                        documentId,
                        ownerId
                );

        assertEquals(
                "Previously extracted warranty information",
                response.warrantyText()
        );

        verify(storage, never()).download(any(String.class));
        verify(ocr, never()).extractText(any(Path.class));
        verify(repository, never()).save(any(Document.class));
    }

    @Test
    void controllerPassesAuthenticatedOwnerToWarrantyService() {

        WarrantyTextExtractionService service =
                mock(WarrantyTextExtractionService.class);

        WarrantyTextExtractionController controller =
                new WarrantyTextExtractionController(service);

        WarrantyTextExtractionResponse expected =
                new WarrantyTextExtractionResponse(
                        documentId,
                        DocumentType.WARRANTY,
                        "warranty.txt",
                        OcrStatus.COMPLETED,
                        "Warranty Duration: 24 Months"
                );

        when(service.extractWarrantyInformation(documentId, ownerId))
                .thenReturn(expected);

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .claim("userId", ownerId.toString())
                .build();

        WarrantyTextExtractionResponse response =
                controller.extractWarrantyInformation(documentId, jwt);

        assertEquals(expected, response);

        verify(service).extractWarrantyInformation(
                documentId,
                ownerId
        );
    }

    @Test
    void controllerRejectsJwtWithoutUserId() {

        WarrantyTextExtractionService service =
                mock(WarrantyTextExtractionService.class);

        WarrantyTextExtractionController controller =
                new WarrantyTextExtractionController(service);

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .claim("sub", "test-customer")
                .build();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.extractWarrantyInformation(
                        documentId,
                        jwt
                )
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());

        verify(service, never()).extractWarrantyInformation(
                any(UUID.class),
                any(UUID.class)
        );
    }

    private Document createDocument(DocumentType documentType)
            throws Exception {

        Document result = new Document();

        Field idField = Document.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(result, documentId);

        result.setOwnerId(ownerId);
        result.setDocumentType(documentType);
        result.setOriginalFileName("warranty.txt");
        result.setStorageKey("documents/" + ownerId + "/warranty-test");
        result.setContentType("text/plain");
        result.setFileSize(1024L);
        result.setUploadStatus(UploadStatus.COMPLETED);
        result.setOcrStatus(OcrStatus.NOT_STARTED);

        return result;
    }
}