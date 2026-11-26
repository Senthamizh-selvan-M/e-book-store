package com.ebookstore.dto.response;

import com.ebookstore.enums.PaymentMethod;
import com.ebookstore.enums.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        UUID orderId,
        String orderNumber,
        @Schema(example = "TXN-9F2C61A0B7D4") String transactionReference,
        PaymentMethod method,
        PaymentStatus status,
        BigDecimal amount,
        @Schema(example = "**** 4242") String maskedInstrument,
        String failureReason,
        Instant paidAt,
        Instant refundedAt,
        Instant createdAt,
        @Schema(example = "Payment successful. Your order is confirmed.") String message) {
}
