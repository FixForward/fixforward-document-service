package com.fixforward.document.dto.ai;

/** Mirrors the agreed AI Service v1 invoice/warranty structured fields. */
public record AiDocumentExtractionFields(
        AiExtractedTextField brand,
        AiExtractedTextField productCategory,
        AiExtractedTextField modelNumber,
        AiExtractedTextField serialNumber,
        AiExtractedTextField purchaseDate,
        AiExtractedTextField purchasePrice,
        AiExtractedTextField currency,
        AiExtractedIntegerField warrantyPeriodMonths,
        AiExtractedTextField warrantyStartDate,
        AiExtractedTextField warrantyEndDate,
        AiExtractedTextField coverageDetails,
        AiExtractedTextField exclusions) {
}
