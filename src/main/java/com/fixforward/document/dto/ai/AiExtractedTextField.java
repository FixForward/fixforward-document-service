package com.fixforward.document.dto.ai;

import java.math.BigDecimal;

/** Text extraction value with advisory confidence and source evidence. */
public record AiExtractedTextField(String value, BigDecimal confidence, String evidence) {
}
