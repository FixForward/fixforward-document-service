package com.fixforward.document.service;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.fixforward.document.dto.InvoiceTextExtractionResponse;
import com.fixforward.document.dto.WarrantyTextExtractionResponse;
import com.fixforward.document.enums.DocumentType;

@Service
public class WarrantyTextExtractionService {

    private final InvoiceTextExtractionService documentTextExtractionService;

    public WarrantyTextExtractionService(
            InvoiceTextExtractionService documentTextExtractionService) {
        this.documentTextExtractionService = documentTextExtractionService;
    }

    public WarrantyTextExtractionResponse extractWarrantyInformation(
            UUID documentId,
            UUID ownerId) {

        InvoiceTextExtractionResponse result =
                documentTextExtractionService.extractDocumentText(
                        documentId,
                        ownerId,
                        DocumentType.WARRANTY
                );

        return new WarrantyTextExtractionResponse(
                result.documentId(),
                DocumentType.WARRANTY,
                result.originalFileName(),
                result.ocrStatus(),
                result.extractedText()
        );
    }
}