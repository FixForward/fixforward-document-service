package com.fixforward.document.service;

import java.util.UUID;
import java.util.List;
import java.time.Duration;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.entity.Document;
import com.fixforward.document.dto.ProviderDocumentPreviewResponse;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.UploadStatus;
import com.fixforward.document.repository.DocumentRepository;

@Service
public class DocumentRetrievalService {

    private final DocumentRepository documentRepository;
    private final DocumentStorageService documentStorageService;

    public DocumentRetrievalService(
            DocumentRepository documentRepository,
            DocumentStorageService documentStorageService) {

        this.documentRepository = documentRepository;
        this.documentStorageService = documentStorageService;
    }

    public List<Document> getDocuments(UUID ownerId) {
        return documentRepository.findAllByOwnerIdOrderByCreatedAtDesc(ownerId);
    }

    public Document getDocument(
            UUID documentId,
            UUID ownerId) {

        return documentRepository
                .findByIdAndOwnerId(documentId, ownerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Document not found"
                ));
    }

    public ProviderDocumentPreviewResponse getProviderPreview(UUID documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
        boolean supportedType = document.getDocumentType() == DocumentType.REPAIR_PHOTO
                || document.getDocumentType() == DocumentType.REPAIR_VIDEO;
        if (!supportedType) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only repair photos and videos can be shared with eligible providers");
        }
        if (document.getUploadStatus() != UploadStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Document is not available for preview");
        }
        Duration validity = Duration.ofMinutes(5);
        Instant expiresAt = Instant.now().plus(validity);
        String previewUrl = documentStorageService.createPresignedDownloadUrl(
                document.getStorageKey(), validity);
        return new ProviderDocumentPreviewResponse(
                document.getId(), document.getDocumentType(), document.getOriginalFileName(),
                document.getContentType(), document.getFileSize(), previewUrl, expiresAt);
    }

    public DocumentDownload downloadDocument(
            UUID documentId,
            UUID ownerId) {

        Document document = getDocument(documentId, ownerId);

        if (document.getUploadStatus() != UploadStatus.COMPLETED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Document is not available for download"
            );
        }

        return new DocumentDownload(
                document,
                documentStorageService.download(
                        document.getStorageKey()
                )
        );
    }
}