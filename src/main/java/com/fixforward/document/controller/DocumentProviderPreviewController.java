package com.fixforward.document.controller;

import java.util.UUID;

import com.fixforward.document.dto.ProviderDocumentPreviewResponse;
import com.fixforward.document.service.DocumentRetrievalService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Internal endpoint used only after Matching Service has verified an eligible provider candidate. */
@RestController
@RequestMapping("/internal/v1/documents")
public class DocumentProviderPreviewController {
    private final DocumentRetrievalService documentRetrievalService;

    public DocumentProviderPreviewController(DocumentRetrievalService documentRetrievalService) {
        this.documentRetrievalService = documentRetrievalService;
    }

    @GetMapping("/{documentId}/provider-preview")
    public ProviderDocumentPreviewResponse getProviderPreview(@PathVariable UUID documentId) {
        return documentRetrievalService.getProviderPreview(documentId);
    }
}
