package com.fixforward.document.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.fixforward.document.dto.ai.AiDocumentExtractionFields;
import com.fixforward.document.dto.ai.AiDocumentExtractionRequest;
import com.fixforward.document.dto.ai.AiDocumentExtractionResponse;
import com.fixforward.document.dto.ai.AiExtractedIntegerField;
import com.fixforward.document.dto.ai.AiExtractedTextField;
import com.fixforward.document.enums.DocumentType;

/** Revalidates AI output against the original OCR text before persistence. */
@Service
public class AiDocumentExtractionResponseValidator {
    private static final String SUPPORTED_SCHEMA_VERSION = "1";
    private static final Pattern CURRENCY_CODE = Pattern.compile("[A-Z]{3}");

    public void validate(AiDocumentExtractionResponse response, AiDocumentExtractionRequest request) {
        if (request == null || request.documentId() == null || request.documentType() == null
                || request.extractedText() == null || request.extractedText().isBlank()) {
            throw new IllegalArgumentException("Original AI extraction request is incomplete.");
        }
        if (response == null) {
            throw new IllegalArgumentException("AI extraction response must not be null.");
        }
        if (!request.documentId().equals(response.documentId())) {
            throw new IllegalArgumentException("AI response document ID does not match the request.");
        }
        if (request.documentType() != response.documentType()) {
            throw new IllegalArgumentException("AI response document type does not match the request.");
        }
        if (!SUPPORTED_SCHEMA_VERSION.equals(response.schemaVersion())) {
            throw new IllegalArgumentException("AI response schema version is not supported.");
        }
        if (response.fields() == null) {
            throw new IllegalArgumentException("AI response fields are missing.");
        }
        if (request.documentType() != DocumentType.INVOICE && request.documentType() != DocumentType.WARRANTY) {
            throw new IllegalArgumentException("Unsupported document type.");
        }

        AiDocumentExtractionFields fields = response.fields();
        String source = normalize(request.extractedText());
        validateText("brand", fields.brand(), source);
        validateText("productCategory", fields.productCategory(), source);
        validateText("modelNumber", fields.modelNumber(), source);
        validateText("serialNumber", fields.serialNumber(), source);
        validateText("purchaseDate", fields.purchaseDate(), source);
        validateText("purchasePrice", fields.purchasePrice(), source);
        validateText("currency", fields.currency(), source);
        validateInteger("warrantyPeriodMonths", fields.warrantyPeriodMonths(), source);
        validateText("warrantyStartDate", fields.warrantyStartDate(), source);
        validateText("warrantyEndDate", fields.warrantyEndDate(), source);
        validateText("coverageDetails", fields.coverageDetails(), source);
        validateText("exclusions", fields.exclusions(), source);

        validateIsoDate("purchaseDate", fields.purchaseDate());
        validateIsoDate("warrantyStartDate", fields.warrantyStartDate());
        validateIsoDate("warrantyEndDate", fields.warrantyEndDate());
        validatePrice(fields.purchasePrice());
        validateCurrency(fields.currency());
        validateWarrantyDateOrder(fields.warrantyStartDate(), fields.warrantyEndDate());
    }

    private void validateText(String name, AiExtractedTextField field, String source) {
        if (field == null) return;
        if (field.value() == null) {
            if (field.confidence() != null || field.evidence() != null) {
                throw new IllegalArgumentException(name + " has confidence/evidence without a value.");
            }
            return;
        }
        if (field.value().isBlank()) {
            throw new IllegalArgumentException(name + " must be null rather than blank when absent.");
        }
        validateConfidence(name, field.confidence());
        validateEvidence(name, field.evidence(), source);
    }

    private void validateInteger(String name, AiExtractedIntegerField field, String source) {
        if (field == null) return;
        if (field.value() == null) {
            if (field.confidence() != null || field.evidence() != null) {
                throw new IllegalArgumentException(name + " has confidence/evidence without a value.");
            }
            return;
        }
        if (field.value() <= 0) {
            throw new IllegalArgumentException(name + " must be a positive number of months.");
        }
        validateConfidence(name, field.confidence());
        validateEvidence(name, field.evidence(), source);
    }

    private void validateConfidence(String name, BigDecimal confidence) {
        if (confidence == null || confidence.compareTo(BigDecimal.ZERO) < 0
                || confidence.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(name + " confidence must be between 0 and 1.");
        }
    }

    private void validateEvidence(String name, String evidence, String source) {
        if (evidence == null || evidence.isBlank() || !source.contains(normalize(evidence))) {
            throw new IllegalArgumentException(name + " evidence is missing or not present in OCR text.");
        }
    }

    private void validateIsoDate(String name, AiExtractedTextField field) {
        if (field == null || field.value() == null) return;
        try {
            LocalDate.parse(field.value());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(name + " must use ISO-8601 yyyy-MM-dd format.", exception);
        }
    }

    private void validatePrice(AiExtractedTextField field) {
        if (field == null || field.value() == null) return;
        try {
            if (new BigDecimal(field.value()).signum() < 0) {
                throw new IllegalArgumentException("Purchase price must not be negative.");
            }
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Purchase price must be a decimal string.", exception);
        }
    }

    private void validateCurrency(AiExtractedTextField field) {
        if (field != null && field.value() != null && !CURRENCY_CODE.matcher(field.value()).matches()) {
            throw new IllegalArgumentException("Currency must be a three-letter uppercase code.");
        }
    }

    private void validateWarrantyDateOrder(AiExtractedTextField startField, AiExtractedTextField endField) {
        if (startField == null || endField == null
                || startField.value() == null || endField.value() == null) return;
        if (LocalDate.parse(endField.value()).isBefore(LocalDate.parse(startField.value()))) {
            throw new IllegalArgumentException("Warranty end date must not be before its start date.");
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
