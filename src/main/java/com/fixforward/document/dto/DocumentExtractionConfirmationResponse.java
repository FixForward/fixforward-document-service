package com.fixforward.document.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;

/**
 * Result of a successful customer confirmation.
 */
public record DocumentExtractionConfirmationResponse(
        UUID documentId,
        DocumentType documentType,
        ExtractionStatus extractionStatus,
        LocalDateTime confirmedAt,
        DocumentExtractionConfirmationFields fields) {
}