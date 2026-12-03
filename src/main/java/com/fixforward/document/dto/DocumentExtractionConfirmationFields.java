package com.fixforward.document.dto;

/**
 * Customer-approved extraction values.
 * Intentionally excludes AI confidence and evidence metadata.
 */
public record DocumentExtractionConfirmationFields(
        String brand,
        String productCategory,
        String modelNumber,
        String serialNumber,
        String purchaseDate,
        String purchasePrice,
        String currency,
        Integer warrantyPeriodMonths,
        String warrantyStartDate,
        String warrantyEndDate,
        String coverageDetails,
        String exclusions) {
}