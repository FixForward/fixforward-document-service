package com.fixforward.document.dto;

import java.util.UUID;

import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.OcrStatus;

public record InvoiceTextExtractionResponse(
        UUID documentId,
        DocumentType documentType,
        String originalFileName,
        OcrStatus ocrStatus,
        String extractedText
) {
    public static InvoiceTextExtractionResponse from(Document document) {
        return new InvoiceTextExtractionResponse(
                document.getId(),
                document.getDocumentType(),
                document.getOriginalFileName(),
                document.getOcrStatus(),
                document.getExtractedText()
        );
    }
}