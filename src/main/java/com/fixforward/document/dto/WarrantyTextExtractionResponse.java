package com.fixforward.document.dto;

import java.util.UUID;

import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.OcrStatus;

public record WarrantyTextExtractionResponse(
        UUID documentId,
        DocumentType documentType,
        String originalFileName,
        OcrStatus ocrStatus,
        String warrantyText
) {
}