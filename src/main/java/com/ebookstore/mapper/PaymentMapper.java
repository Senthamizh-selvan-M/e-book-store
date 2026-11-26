package com.ebookstore.mapper;

import com.ebookstore.dto.response.PaymentResponse;
import com.ebookstore.entity.Payment;
import com.ebookstore.enums.PaymentStatus;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

    public PaymentResponse toResponse(Payment p) {
        return toResponse(p, defaultMessage(p.getStatus()));
    }

    public PaymentResponse toResponse(Payment p, String message) {
        return new PaymentResponse(p.getId(), p.getOrder().getId(), p.getOrder().getOrderNumber(),
                p.getTransactionReference(), p.getMethod(), p.getStatus(), p.getAmount(), p.getMaskedInstrument(),
                p.getFailureReason(), p.getPaidAt(), p.getRefundedAt(), p.getCreatedAt(), message);
    }

    private String defaultMessage(PaymentStatus status) {
        return switch (status) {
            case SUCCESS -> "Payment successful.";
            case PENDING_COD -> "Cash on delivery selected. Pay when the order is delivered.";
            case FAILED -> "Payment failed.";
            case REFUNDED -> "Payment refunded.";
            case CANCELLED -> "Payment cancelled.";
            case PENDING -> "Payment pending.";
        };
    }
}
