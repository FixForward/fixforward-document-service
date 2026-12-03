package com.fixforward.document.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import com.fixforward.document.dto.DocumentResponse;
import com.fixforward.document.dto.DocumentUploadResponse;
import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;
import com.fixforward.document.enums.OcrStatus;
import com.fixforward.document.enums.UploadStatus;
import com.fixforward.document.repository.DocumentRepository;

class DocumentMetadataTest {

    private DocumentRepository repository;
    private DocumentStorageService storageService;
    private FileTypeValidationService typeValidator;
    private DocumentFileSizeValidationService sizeValidator;
    private DocumentUploadService uploadService;

    private UUID ownerId;
    private UUID productId;

    @BeforeEach
    void setUp() {
        repository = mock(DocumentRepository.class);
        storageService = mock(DocumentStorageService.class);
        typeValidator = mock(FileTypeValidationService.class);
        sizeValidator = mock(DocumentFileSizeValidationService.class);

        uploadService = new DocumentUploadService(
                repository,
                storageService,
                typeValidator,
                sizeValidator
        );

        ownerId = UUID.randomUUID();
        productId = UUID.randomUUID();

        when(repository.save(any(Document.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void uploadPersistsAllDocumentMetadata() throws Exception {
        MultipartFile file = mock(MultipartFile.class);

        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn("invoice.pdf");
        when(file.getContentType()).thenReturn("application/pdf");
        when(file.getSize()).thenReturn(2048L);

        Document saved = uploadService.upload(
                file,
                DocumentType.INVOICE,
                ownerId,
                productId
        );

        assertEquals(ownerId, saved.getOwnerId());
        assertEquals(productId, saved.getProductId());
        assertEquals(DocumentType.INVOICE, saved.getDocumentType());
        assertEquals("invoice.pdf", saved.getOriginalFileName());
        assertEquals("application/pdf", saved.getContentType());
        assertEquals(2048L, saved.getFileSize());
        assertTrue(saved.getStorageKey().startsWith(
                "documents/" + ownerId + "/"
        ));
        assertEquals(UploadStatus.COMPLETED, saved.getUploadStatus());

        verify(typeValidator).validate(file);
        verify(sizeValidator).validate(file);
        verify(storageService).upload(
                saved.getStorageKey(),
                file,
                "application/pdf"
        );
        verify(repository).save(any(Document.class));
    }

    @Test
    void uploadUsesFallbackContentTypeWhenMissing() throws Exception {
        MultipartFile file = mock(MultipartFile.class);

        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn("invoice.pdf");
        when(file.getContentType()).thenReturn(null);
        when(file.getSize()).thenReturn(1024L);

        Document saved = uploadService.upload(
                file,
                DocumentType.INVOICE,
                ownerId,
                null
        );

        assertEquals(
                "application/octet-stream",
                saved.getContentType()
        );

        assertEquals(null, saved.getProductId());

        verify(storageService).upload(
                saved.getStorageKey(),
                file,
                "application/octet-stream"
        );
    }

    @Test
    void newDocumentHasCorrectProcessingStatusDefaults() {
        Document document = new Document();

        assertEquals(UploadStatus.PENDING, document.getUploadStatus());
        assertEquals(OcrStatus.NOT_STARTED, document.getOcrStatus());
        assertEquals(
                ExtractionStatus.NOT_STARTED,
                document.getExtractionStatus()
        );
    }

    @Test
    void uploadAndRetrievalResponsesMapDocumentMetadata() throws Exception {
        Document document = new Document();

        document.setOwnerId(ownerId);
        document.setProductId(productId);
        document.setDocumentType(DocumentType.WARRANTY);
        document.setOriginalFileName("warranty.pdf");
        document.setStorageKey("documents/" + ownerId + "/test-object");
        document.setContentType("application/pdf");
        document.setFileSize(4096L);
        document.setUploadStatus(UploadStatus.COMPLETED);

        Method onCreate = Document.class.getDeclaredMethod("onCreate");
        onCreate.setAccessible(true);
        onCreate.invoke(document);

        LocalDateTime createdAt = document.getCreatedAt();

        assertNotNull(createdAt);
        assertNotNull(document.getUpdatedAt());

        DocumentUploadResponse uploadResponse =
                DocumentUploadResponse.from(document);

        DocumentResponse retrievalResponse =
                DocumentResponse.from(document);

        assertEquals(document.getId(), uploadResponse.id());
        assertEquals(ownerId, uploadResponse.ownerId());
        assertEquals(productId, uploadResponse.productId());
        assertEquals(DocumentType.WARRANTY, uploadResponse.documentType());
        assertEquals("warranty.pdf", uploadResponse.originalFileName());
        assertEquals("application/pdf", uploadResponse.contentType());
        assertEquals(4096L, uploadResponse.fileSize());
        assertEquals(UploadStatus.COMPLETED, uploadResponse.uploadStatus());
        assertEquals(OcrStatus.NOT_STARTED, uploadResponse.ocrStatus());
        assertEquals(
                ExtractionStatus.NOT_STARTED,
                uploadResponse.extractionStatus()
        );
        assertEquals(createdAt, uploadResponse.createdAt());

        assertEquals(document.getId(), retrievalResponse.id());
        assertEquals(ownerId, retrievalResponse.ownerId());
        assertEquals(productId, retrievalResponse.productId());
        assertEquals(DocumentType.WARRANTY, retrievalResponse.documentType());
        assertEquals("warranty.pdf", retrievalResponse.originalFileName());
        assertEquals("application/pdf", retrievalResponse.contentType());
        assertEquals(4096L, retrievalResponse.fileSize());
        assertEquals(UploadStatus.COMPLETED, retrievalResponse.uploadStatus());
        assertEquals(createdAt, retrievalResponse.createdAt());
    }
}