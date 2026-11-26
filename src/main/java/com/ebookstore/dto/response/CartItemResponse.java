package com.ebookstore.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CartItemResponse(UUID bookId, String title, String author, String imageUrl, BigDecimal unitPrice,
                               int quantity, BigDecimal lineTotal, int availableStock,
                               LocalDate estimatedDeliveryDate) {
}
