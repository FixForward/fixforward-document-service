package com.fixforward.document.service;

import java.util.UUID;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.entity.Document;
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