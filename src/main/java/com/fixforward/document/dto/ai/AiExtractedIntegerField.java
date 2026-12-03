package com.fixforward.document.dto.ai;

import java.math.BigDecimal;

/** Integer extraction value with advisory confidence and source evidence. */
public record AiExtractedIntegerField(Integer value, BigDecimal confidence, String evidence) {
}
