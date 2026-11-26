package com.ebookstore.enums;

import java.util.EnumSet;
import java.util.Set;

public enum OrderStatus {
    CREATED,
    PENDING_PAYMENT,
    CONFIRMED,
    PROCESSING,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    PAYMENT_FAILED;

    /** Statuses in which the customer has actually purchased the books. */
    public static final Set<OrderStatus> PURCHASED = EnumSet.of(CONFIRMED, PROCESSING, SHIPPED, DELIVERED);

    /** Statuses from which a customer may cancel (subject to the 48 hour window). */
    public static final Set<OrderStatus> CANCELLABLE = EnumSet.of(PENDING_PAYMENT, CONFIRMED, PROCESSING, SHIPPED);
}
