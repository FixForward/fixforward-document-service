package com.fixforward.document.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.UploadStatus;
import com.fixforward.document.repository.DocumentRepository;

class DocumentOwnershipTest {

    private DocumentRepository repository;
    private DocumentStorageService storageService;
    private DocumentRetrievalService retrievalService;

    private UUID documentId;
    private UUID ownerId;
    private UUID otherOwnerId;

    private Document document;

    @BeforeEach
    void setUp() {
        repository = mock(DocumentRepository.class);
        storageService = mock(DocumentStorageService.class);

        retrievalService = new DocumentRetrievalService(
                repository,
                storageService
        );

        documentId = UUID.randomUUID();
        ownerId = UUID.randomUUID();
        otherOwnerId = UUID.randomUUID();

        document = new Document();
        document.setOwnerId(ownerId);
        document.setDocumentType(DocumentType.INVOICE);
        document.setOriginalFileName("invoice.pdf");
        document.setStorageKey("documents/" + ownerId + "/invoice");
        document.setContentType("application/pdf");
        document.setFileSize(1024L);
        document.setUploadStatus(UploadStatus.COMPLETED);
    }

    @Test
    void documentOwnerCanRetrieveMetadata() {
        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        Document result = retrievalService.getDocument(documentId, ownerId);

        assertSame(document, result);
        verify(repository).findByIdAndOwnerId(documentId, ownerId);
    }

    @Test
    void differentOwnerCannotRetrieveMetadata() {
        when(repository.findByIdAndOwnerId(documentId, otherOwnerId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> retrievalService.getDocument(documentId, otherOwnerId)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(repository).findByIdAndOwnerId(documentId, otherOwnerId);
    }

    @Test
    void differentOwnerCannotDownloadDocument() {
        when(repository.findByIdAndOwnerId(documentId, otherOwnerId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> retrievalService.downloadDocument(documentId, otherOwnerId)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());

        verify(repository).findByIdAndOwnerId(documentId, otherOwnerId);
        verify(storageService, never()).download(
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void incompleteDocumentCannotBeDownloaded() {
        document.setUploadStatus(UploadStatus.PENDING);

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> retrievalService.downloadDocument(documentId, ownerId)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());

        verify(storageService, never()).download(
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void ownerCanDownloadCompletedDocument() {
        ByteArrayInputStream expectedStream =
                new ByteArrayInputStream(new byte[] { 1, 2, 3 });

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        when(storageService.download(document.getStorageKey()))
                .thenReturn(expectedStream);

        DocumentDownload result =
                retrievalService.downloadDocument(documentId, ownerId);

        assertSame(document, result.document());
        assertSame(expectedStream, result.inputStream());

        verify(storageService).download(document.getStorageKey());
    }

    @Test
    void uploadRejectsMissingOwnerBeforeStorageOrPersistence() throws Exception {
        DocumentRepository uploadRepository = mock(DocumentRepository.class);
        DocumentStorageService uploadStorage = mock(DocumentStorageService.class);
        FileTypeValidationService typeValidator =
                mock(FileTypeValidationService.class);
        DocumentFileSizeValidationService sizeValidator =
                mock(DocumentFileSizeValidationService.class);

        DocumentUploadService uploadService = new DocumentUploadService(
                uploadRepository,
                uploadStorage,
                typeValidator,
                sizeValidator
        );

        MultipartFile file = mock(MultipartFile.class);

        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn("invoice.pdf");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> uploadService.upload(
                        file,
                        DocumentType.INVOICE,
                        null,
                        null
                )
        );

        assertEquals(
                "Authenticated owner ID is required",
                exception.getMessage()
        );

        verifyNoInteractions(
                uploadRepository,
                uploadStorage,
                typeValidator,
                sizeValidator
        );
    }
}