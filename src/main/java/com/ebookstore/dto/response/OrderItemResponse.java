package com.ebookstore.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemResponse(UUID bookId, String title, String author, String imageUrl, BigDecimal unitPrice,
                                int quantity, BigDecimal lineTotal) {
}
