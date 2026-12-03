package com.fixforward.document.dto;

import java.util.UUID;
import com.fixforward.document.dto.ai.AiDocumentExtractionFields;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;

/** AI result returned to the customer as pending confirmation. */
public record DocumentStructuredExtractionResponse(
        UUID documentId,
        DocumentType documentType,
        ExtractionStatus extractionStatus,
        String schemaVersion,
        AiDocumentExtractionFields fields) {
}
