package com.fixforward.document.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fixforward.document.dto.ai.AiDocumentExtractionFields;
import com.fixforward.document.dto.ai.AiDocumentExtractionRequest;
import com.fixforward.document.dto.ai.AiDocumentExtractionResponse;
import com.fixforward.document.dto.ai.AiExtractedIntegerField;
import com.fixforward.document.dto.ai.AiExtractedTextField;
import com.fixforward.document.enums.DocumentType;

class AiDocumentExtractionResponseValidatorTests {
    private static final String SOURCE = "Brand: Example Brand\n"
            + "Product: Washing Machine\n"
            + "Purchase Date: 2026-11-30\n"
            + "Invoice Amount: INR 25000\n"
            + "Currency: INR\n"
            + "Warranty: 24 Months\n"
            + "Coverage Start Date: 2026-11-30\n"
            + "Coverage End Date: 2028-11-29\n"
            + "Coverage: Motor and electrical components\n"
            + "Exclusions: Physical damage";

    private AiDocumentExtractionResponseValidator validator;
    private UUID id;
    private AiDocumentExtractionRequest request;

    @BeforeEach
    void setUp() {
        validator = new AiDocumentExtractionResponseValidator();
        id = UUID.randomUUID();
        request = new AiDocumentExtractionRequest(id, DocumentType.INVOICE, SOURCE);
    }

    @Test
    void acceptsResponseWithEvidenceInOcrSource() {
        assertDoesNotThrow(() -> validator.validate(validResponse(), request));
    }

    @Test
    void rejectsMismatchedDocumentId() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                new AiDocumentExtractionResponse(UUID.randomUUID(), DocumentType.INVOICE, "1", validFields()), request));
    }

    @Test
    void rejectsUnsupportedSchema() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                new AiDocumentExtractionResponse(id, DocumentType.INVOICE, "2", validFields()), request));
    }

    @Test
    void rejectsConfidenceAboveOne() {
        AiDocumentExtractionFields f = withBrand(
                new AiExtractedTextField("Example Brand", new BigDecimal("1.01"), "Brand: Example Brand"));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                new AiDocumentExtractionResponse(id, DocumentType.INVOICE, "1", f), request));
    }

    @Test
    void rejectsEvidenceNotPresentInSource() {
        AiDocumentExtractionFields f = withBrand(
                new AiExtractedTextField("Fabricated", new BigDecimal("0.9"), "Brand: Fabricated"));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                new AiDocumentExtractionResponse(id, DocumentType.INVOICE, "1", f), request));
    }

    @Test
    void rejectsNonIsoPurchaseDate() {
        AiDocumentExtractionFields f = new AiDocumentExtractionFields(
                validFields().brand(), validFields().productCategory(), null, null,
                new AiExtractedTextField("30/11/2026", new BigDecimal("0.9"), "Purchase Date: 2026-11-30"),
                null, null, null, null, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                new AiDocumentExtractionResponse(id, DocumentType.INVOICE, "1", f), request));
    }

    @Test
    void rejectsInvalidCurrencyCode() {
        AiDocumentExtractionFields f = new AiDocumentExtractionFields(
                null, null, null, null, null, null,
                new AiExtractedTextField("Rs.", new BigDecimal("0.9"), "Currency: INR"),
                null, null, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                new AiDocumentExtractionResponse(id, DocumentType.INVOICE, "1", f), request));
    }

    @Test
    void rejectsWarrantyEndDateBeforeStartDate() {
        AiDocumentExtractionFields f = new AiDocumentExtractionFields(
                null, null, null, null, null, null, null, null,
                new AiExtractedTextField("2028-11-29", new BigDecimal("0.9"), "Coverage Start Date: 2026-11-30"),
                new AiExtractedTextField("2026-11-30", new BigDecimal("0.9"), "Coverage End Date: 2028-11-29"),
                null, null);
        AiDocumentExtractionRequest warrantyRequest = new AiDocumentExtractionRequest(id, DocumentType.WARRANTY, SOURCE);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                new AiDocumentExtractionResponse(id, DocumentType.WARRANTY, "1", f), warrantyRequest));
    }

    private AiDocumentExtractionResponse validResponse() {
        return new AiDocumentExtractionResponse(id, DocumentType.INVOICE, "1", validFields());
    }

    private AiDocumentExtractionFields withBrand(AiExtractedTextField brand) {
        AiDocumentExtractionFields f = validFields();
        return new AiDocumentExtractionFields(brand, f.productCategory(), f.modelNumber(), f.serialNumber(),
                f.purchaseDate(), f.purchasePrice(), f.currency(), f.warrantyPeriodMonths(),
                f.warrantyStartDate(), f.warrantyEndDate(), f.coverageDetails(), f.exclusions());
    }

    private AiDocumentExtractionFields validFields() {
        return new AiDocumentExtractionFields(
                new AiExtractedTextField("Example Brand", new BigDecimal("0.98"), "Brand: Example Brand"),
                new AiExtractedTextField("Washing Machine", new BigDecimal("0.96"), "Product: Washing Machine"),
                null, null,
                new AiExtractedTextField("2026-11-30", new BigDecimal("0.99"), "Purchase Date: 2026-11-30"),
                new AiExtractedTextField("25000.00", new BigDecimal("0.97"), "Invoice Amount: INR 25000"),
                new AiExtractedTextField("INR", new BigDecimal("0.97"), "Currency: INR"),
                new AiExtractedIntegerField(24, new BigDecimal("0.95"), "Warranty: 24 Months"),
                new AiExtractedTextField("2026-11-30", new BigDecimal("0.9"), "Coverage Start Date: 2026-11-30"),
                new AiExtractedTextField("2028-11-29", new BigDecimal("0.9"), "Coverage End Date: 2028-11-29"),
                new AiExtractedTextField("Motor and electrical components", new BigDecimal("0.9"),
                        "Coverage: Motor and electrical components"),
                new AiExtractedTextField("Physical damage", new BigDecimal("0.9"), "Exclusions: Physical damage"));
    }
}
