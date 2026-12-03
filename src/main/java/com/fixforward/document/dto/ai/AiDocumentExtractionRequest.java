package com.fixforward.document.dto.ai;

import java.util.UUID;
import com.fixforward.document.enums.DocumentType;

/** Internal request sent after Document Service authorizes the document. */
public record AiDocumentExtractionRequest(UUID documentId, DocumentType documentType, String extractedText) {
}
