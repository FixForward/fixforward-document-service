package com.fixforward.document.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.fixforward.document.dto.DocumentExtractionConfirmationFields;

/**
 * Validates customer-approved extraction values.
 *
 * Unlike the AI response validator, this validator does not require
 * OCR evidence or AI confidence for customer-entered corrections.
 */
@Service
public class DocumentExtractionConfirmationValidator {

    private static final Pattern CURRENCY_CODE =
            Pattern.compile("[A-Z]{3}");

    public DocumentExtractionConfirmationFields validateAndNormalize(
            DocumentExtractionConfirmationFields fields) {

        if (fields == null) {
            throw new IllegalArgumentException(
                    "Customer-approved fields must not be null.");
        }

        String brand = normalize(fields.brand());
        String productCategory = normalize(fields.productCategory());
        String modelNumber = normalize(fields.modelNumber());
        String serialNumber = normalize(fields.serialNumber());

        String purchaseDate = normalize(fields.purchaseDate());
        String purchasePrice = normalize(fields.purchasePrice());
        String currency = normalize(fields.currency());

        String warrantyStartDate = normalize(fields.warrantyStartDate());
        String warrantyEndDate = normalize(fields.warrantyEndDate());

        String coverageDetails = normalize(fields.coverageDetails());
        String exclusions = normalize(fields.exclusions());

        validateIsoDate("purchaseDate", purchaseDate);
        validateIsoDate("warrantyStartDate", warrantyStartDate);
        validateIsoDate("warrantyEndDate", warrantyEndDate);

        validatePurchasePrice(purchasePrice);
        validateCurrency(currency);
        validateWarrantyPeriod(fields.warrantyPeriodMonths());

        validateWarrantyDateOrder(
                warrantyStartDate,
                warrantyEndDate);

        return new DocumentExtractionConfirmationFields(
                brand,
                productCategory,
                modelNumber,
                serialNumber,
                purchaseDate,
                purchasePrice,
                currency,
                fields.warrantyPeriodMonths(),
                warrantyStartDate,
                warrantyEndDate,
                coverageDetails,
                exclusions);
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.strip();
    }

    private void validateIsoDate(String name, String value) {
        if (value == null) {
            return;
        }

        try {
            LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(
                    name + " must use ISO-8601 yyyy-MM-dd format.",
                    exception);
        }
    }

    private void validatePurchasePrice(String value) {
        if (value == null) {
            return;
        }

        try {
            if (new BigDecimal(value).signum() < 0) {
                throw new IllegalArgumentException(
                        "Purchase price must not be negative.");
            }
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "Purchase price must be a valid decimal string.",
                    exception);
        }
    }

    private void validateCurrency(String value) {
        if (value == null) {
            return;
        }

        if (!CURRENCY_CODE.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "Currency must be a three-letter uppercase code.");
        }
    }

    private void validateWarrantyPeriod(Integer months) {
        if (months != null && months <= 0) {
            throw new IllegalArgumentException(
                    "Warranty period must be a positive number of months.");
        }
    }

    private void validateWarrantyDateOrder(
            String startDate,
            String endDate) {

        if (startDate == null || endDate == null) {
            return;
        }

        if (LocalDate.parse(endDate).isBefore(LocalDate.parse(startDate))) {
            throw new IllegalArgumentException(
                    "Warranty end date cannot be before warranty start date.");
        }
    }
}