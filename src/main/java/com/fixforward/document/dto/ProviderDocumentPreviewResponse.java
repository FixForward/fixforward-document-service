package com.fixforward.document.dto;

import java.time.Instant;
import java.util.UUID;

import com.fixforward.document.enums.DocumentType;

/** Short-lived provider preview link; never includes document owner identity. */
public record ProviderDocumentPreviewResponse(
        UUID documentId,
        DocumentType documentType,
        String originalFileName,
        String contentType,
        Long fileSize,
        String previewUrl,
        Instant expiresAt) {
}
