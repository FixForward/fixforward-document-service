package com.fixforward.document.dto;

/**
 * Request submitted by the authenticated customer
 * after reviewing and correcting extracted information.
 */
public record DocumentExtractionConfirmationRequest(
        DocumentExtractionConfirmationFields fields) {
}