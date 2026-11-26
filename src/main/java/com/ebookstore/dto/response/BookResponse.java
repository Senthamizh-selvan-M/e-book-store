package com.ebookstore.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record BookResponse(
        UUID id,
        @Schema(example = "Clean Code") String title,
        @Schema(example = "Robert C. Martin") String author,
        @Schema(example = "9780132350884") String isbn,
        String description,
        @Schema(example = "https://covers.openlibrary.org/b/isbn/9780132350884-M.jpg") String imageUrl,
        @Schema(example = "37.99") BigDecimal price,
        int stockQuantity,
        boolean inStock,
        @Schema(example = "4.70") BigDecimal rating,
        int ratingCount,
        int soldCount,
        UUID categoryId,
        String categoryName,
        UUID publisherId,
        String publisherName,
        int estimatedDeliveryDays,
        @Schema(description = "Tentative delivery date; null when the book is out of stock")
        LocalDate estimatedDeliveryDate) {
}
