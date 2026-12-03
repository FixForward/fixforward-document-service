package com.fixforward.document.service;

import java.io.IOException;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.UploadStatus;
import com.fixforward.document.repository.DocumentRepository;

@Service
public class DocumentUploadService {

    private final DocumentRepository documentRepository;
    private final DocumentStorageService documentStorageService;
    private final FileTypeValidationService fileTypeValidationService;
    private final DocumentFileSizeValidationService documentFileSizeValidationService;

    public DocumentUploadService(
            DocumentRepository documentRepository,
            DocumentStorageService documentStorageService,
            FileTypeValidationService fileTypeValidationService,
            DocumentFileSizeValidationService documentFileSizeValidationService) {
        this.documentRepository = documentRepository;
        this.documentStorageService = documentStorageService;
        this.fileTypeValidationService = fileTypeValidationService;
        this.documentFileSizeValidationService = documentFileSizeValidationService;
    }

    public Document upload(
            MultipartFile file,
            DocumentType documentType,
            UUID ownerId,
            UUID productId) throws IOException {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "Uploaded file must not be empty");
        }

        if (documentType == null) {
            throw new IllegalArgumentException(
                    "Document type is required");
        }

        if (ownerId == null) {
            throw new IllegalArgumentException(
                    "Authenticated owner ID is required");
        }

        String originalFileName = file.getOriginalFilename();

        if (originalFileName == null || originalFileName.isBlank()) {
            throw new IllegalArgumentException(
                    "Original file name is required");
        }

        fileTypeValidationService.validate(file);
        documentFileSizeValidationService.validate(file);

        String contentType = file.getContentType();

        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }

        long fileSize = file.getSize();

        String storageKey =
                "documents/" + ownerId + "/" + UUID.randomUUID();

        documentStorageService.upload(
                storageKey,
                file,
                contentType
        );

        Document document = new Document();

        document.setOwnerId(ownerId);
        document.setProductId(productId);
        document.setDocumentType(documentType);
        document.setOriginalFileName(originalFileName);
        document.setStorageKey(storageKey);
        document.setContentType(contentType);
        document.setFileSize(fileSize);
        document.setUploadStatus(UploadStatus.COMPLETED);

        try {
            return documentRepository.save(document);

        } catch (RuntimeException persistenceException) {

            try {
                documentStorageService.delete(storageKey);
            } catch (RuntimeException cleanupException) {
                persistenceException.addSuppressed(cleanupException);
            }

            throw persistenceException;
        }
    }
}