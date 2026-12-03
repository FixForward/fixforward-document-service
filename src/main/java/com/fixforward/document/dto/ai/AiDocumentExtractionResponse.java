package com.fixforward.document.dto.ai;

import java.util.UUID;
import com.fixforward.document.enums.DocumentType;

/** Typed response received from the internal AI Service extraction endpoint. */
public record AiDocumentExtractionResponse(
        UUID documentId,
        DocumentType documentType,
        String schemaVersion,
        AiDocumentExtractionFields fields) {
}
