package com.fixforward.document.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;
import com.fixforward.document.enums.OcrStatus;
import com.fixforward.document.enums.UploadStatus;

public record DocumentUploadResponse(
        UUID id,
        UUID ownerId,
        UUID productId,
        DocumentType documentType,
        String originalFileName,
        String contentType,
        Long fileSize,
        UploadStatus uploadStatus,
        OcrStatus ocrStatus,
        ExtractionStatus extractionStatus,
        LocalDateTime createdAt
) {

    public static DocumentUploadResponse from(Document document) {
        return new DocumentUploadResponse(
                document.getId(),
                document.getOwnerId(),
                document.getProductId(),
                document.getDocumentType(),
                document.getOriginalFileName(),
                document.getContentType(),
                document.getFileSize(),
                document.getUploadStatus(),
                document.getOcrStatus(),
                document.getExtractionStatus(),
                document.getCreatedAt()
        );
    }
}
