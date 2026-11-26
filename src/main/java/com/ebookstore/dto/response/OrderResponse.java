package com.ebookstore.dto.response;

import com.ebookstore.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        @Schema(example = "EBS-20250115-AB12CD34") String orderNumber,
        OrderStatus status,
        List<OrderItemResponse> items,
        ShippingAddressResponse shippingAddress,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal shippingFee,
        int pointsRedeemed,
        BigDecimal pointsDiscount,
        BigDecimal totalAmount,
        Instant placedAt,
        Instant confirmedAt,
        Instant cancelledAt,
        @Schema(description = "True while the order can still be cancelled (within 48 hours of purchase)")
        boolean cancellable,
        Instant cancellableUntil,
        LocalDate estimatedDeliveryDate,
        PaymentResponse payment) {
}
