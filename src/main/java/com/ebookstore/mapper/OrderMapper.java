package com.ebookstore.mapper;

import com.ebookstore.config.AppProperties;
import com.ebookstore.dto.response.OrderItemResponse;
import com.ebookstore.dto.response.OrderResponse;
import com.ebookstore.dto.response.ShippingAddressResponse;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.OrderItem;
import com.ebookstore.entity.ShippingAddress;
import com.ebookstore.enums.OrderStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.stereotype.Component;

@Component
public class OrderMapper {

    private final PaymentMapper paymentMapper;
    private final Clock clock;
    private final Duration cancellationWindow;

    public OrderMapper(PaymentMapper paymentMapper, Clock clock, AppProperties properties) {
        this.paymentMapper = paymentMapper;
        this.clock = clock;
        this.cancellationWindow = Duration.ofHours(properties.orders().cancellationWindowHours());
    }

    public OrderResponse toResponse(Order o) {
        Instant cancellableUntil = o.getPlacedAt().plus(cancellationWindow);
        boolean cancellable = OrderStatus.CANCELLABLE.contains(o.getStatus()) && !Instant.now(clock).isAfter(cancellableUntil);
        LocalDate eta = null;
        if (OrderStatus.PURCHASED.contains(o.getStatus()) || o.getStatus() == OrderStatus.PENDING_PAYMENT) {
            int days = o.getItems().stream().mapToInt(i -> i.getBook().getEstimatedDeliveryDays()).max().orElse(0);
            eta = o.getPlacedAt().atZone(ZoneOffset.UTC).toLocalDate().plusDays(days);
        }
        return new OrderResponse(o.getId(), o.getOrderNumber(), o.getStatus(),
                o.getItems().stream().map(this::toItem).toList(), toShipping(o.getShippingAddress()),
                o.getSubtotal(), o.getDiscountAmount(), o.getShippingFee(), o.getPointsRedeemed(),
                o.getPointsDiscount(), o.getTotalAmount(), o.getPlacedAt(), o.getConfirmedAt(), o.getCancelledAt(),
                cancellable, cancellableUntil, eta,
                o.getPayment() == null ? null : paymentMapper.toResponse(o.getPayment()));
    }

    private OrderItemResponse toItem(OrderItem i) {
        return new OrderItemResponse(i.getBook().getId(), i.getTitle(), i.getAuthor(), i.getBook().getImageUrl(),
                i.getUnitPrice(), i.getQuantity(), i.getLineTotal());
    }

    private ShippingAddressResponse toShipping(ShippingAddress a) {
        return a == null ? null : new ShippingAddressResponse(a.getFullName(), a.getPhone(), a.getAddressLine(),
                a.getCity(), a.getState(), a.getPostalCode(), a.getCountry());
    }
}
