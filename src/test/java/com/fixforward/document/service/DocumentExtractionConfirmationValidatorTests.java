package com.fixforward.document.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fixforward.document.dto.DocumentExtractionConfirmationFields;

class DocumentExtractionConfirmationValidatorTests {

    private DocumentExtractionConfirmationValidator validator;

    @BeforeEach
    void setUp() {
        validator = new DocumentExtractionConfirmationValidator();
    }

    @Test
    void acceptsValidCustomerApprovedFields() {

        DocumentExtractionConfirmationFields input =
                new DocumentExtractionConfirmationFields(
                        "Example Brand",
                        "Washing Machine",
                        "WM-100",
                        "SN-12345",
                        "2026-11-30",
                        "25000.00",
                        "INR",
                        24,
                        "2026-11-30",
                        "2028-11-29",
                        "Motor and electrical components",
                        "Physical damage");

        DocumentExtractionConfirmationFields result =
                validator.validateAndNormalize(input);

        assertEquals("Example Brand", result.brand());
        assertEquals("25000.00", result.purchasePrice());
        assertEquals("INR", result.currency());
        assertEquals(24, result.warrantyPeriodMonths());
    }

    @Test
    void trimsCustomerInput() {

        DocumentExtractionConfirmationFields input =
                new DocumentExtractionConfirmationFields(
                        " Example Brand ",
                        " Washing Machine ",
                        null,
                        null,
                        null,
                        " 25000.00 ",
                        " INR ",
                        null,
                        null,
                        null,
                        null,
                        null);

        DocumentExtractionConfirmationFields result =
                validator.validateAndNormalize(input);

        assertEquals("Example Brand", result.brand());
        assertEquals("Washing Machine", result.productCategory());
        assertEquals("25000.00", result.purchasePrice());
        assertEquals("INR", result.currency());
    }

    @Test
    void convertsBlankOptionalValuesToNull() {

        DocumentExtractionConfirmationFields input =
                new DocumentExtractionConfirmationFields(
                        " ",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);

        DocumentExtractionConfirmationFields result =
                validator.validateAndNormalize(input);

        assertNull(result.brand());
        assertNull(result.purchasePrice());
    }

    @Test
    void rejectsNullFieldsObject() {

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateAndNormalize(null));
    }

    @Test
    void rejectsInvalidPurchaseDate() {

        DocumentExtractionConfirmationFields input =
                fields("30-11-2026", null, null, null, null);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateAndNormalize(input));
    }

    @Test
    void rejectsInvalidPurchasePrice() {

        DocumentExtractionConfirmationFields input =
                fields(null, "invalid-price", null, null, null);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateAndNormalize(input));
    }

    @Test
    void rejectsNegativePurchasePrice() {

        DocumentExtractionConfirmationFields input =
                fields(null, "-100", null, null, null);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateAndNormalize(input));
    }

    @Test
    void acceptsZeroPurchasePrice() {

        DocumentExtractionConfirmationFields input =
                fields(null, "0", null, null, null);

        DocumentExtractionConfirmationFields result =
                validator.validateAndNormalize(input);

        assertEquals("0", result.purchasePrice());
    }

    @Test
    void rejectsInvalidCurrency() {

        DocumentExtractionConfirmationFields input =
                fields(null, null, "inr", null, null);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateAndNormalize(input));
    }

    @Test
    void rejectsNonPositiveWarrantyPeriod() {

        DocumentExtractionConfirmationFields input =
                fields(null, null, null, 0, null);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateAndNormalize(input));
    }

    @Test
    void rejectsWarrantyEndBeforeStart() {

        DocumentExtractionConfirmationFields input =
                fields(null, null, null, 24,
                        "2028-11-29", "2026-11-30");

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateAndNormalize(input));
    }

    private DocumentExtractionConfirmationFields fields(
            String purchaseDate,
            String purchasePrice,
            String currency,
            Integer warrantyMonths,
            String warrantyStartDate,
            String warrantyEndDate) {

        return new DocumentExtractionConfirmationFields(
                "Example Brand",
                "Washing Machine",
                null,
                null,
                purchaseDate,
                purchasePrice,
                currency,
                warrantyMonths,
                warrantyStartDate,
                warrantyEndDate,
                null,
                null);
    }

    private DocumentExtractionConfirmationFields fields(
            String purchaseDate,
            String purchasePrice,
            String currency,
            Integer warrantyMonths,
            String warrantyEndDate) {

        return fields(
                purchaseDate,
                purchasePrice,
                currency,
                warrantyMonths,
                null,
                warrantyEndDate);
    }
}