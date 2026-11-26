package com.ebookstore.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.UUID;

/** Query parameters of the catalogue list and search endpoints. */
public record BookSearchCriteria(
        @Schema(description = "Matches title, author, ISBN or description (case-insensitive)", example = "java")
        @Size(max = 100) String keyword,
        @Size(max = 200) String title,
        @Size(max = 150) String author,
        @Size(max = 20) String isbn,
        UUID categoryId,
        UUID publisherId,
        @PositiveOrZero BigDecimal minPrice,
        @PositiveOrZero BigDecimal maxPrice,
        @Schema(description = "true: only books in stock; false: only out-of-stock books") Boolean inStock,
        @Schema(description = "title | price | rating | popularity", defaultValue = "title")
        @Pattern(regexp = "(?i)^(title|price|rating|popularity)$", message = "must be one of title, price, rating, popularity")
        String sortBy,
        @Schema(description = "asc | desc", defaultValue = "asc")
        @Pattern(regexp = "(?i)^(asc|desc)$", message = "must be asc or desc") String direction,
        @Schema(description = "Zero-based page index", defaultValue = "0") @Min(0) Integer page,
        @Schema(description = "Page size (max 100)", defaultValue = "12") @Min(1) @Max(100) Integer size) {

    public BookSearchCriteria {
        sortBy = sortBy == null || sortBy.isBlank() ? "title" : sortBy;
        direction = direction == null || direction.isBlank() ? "asc" : direction;
        page = page == null ? 0 : page;
        size = size == null ? 12 : size;
    }

    public BookSearchCriteria withCategory(UUID id) {
        return new BookSearchCriteria(keyword, title, author, isbn, id, publisherId, minPrice, maxPrice, inStock,
                sortBy, direction, page, size);
    }

    public BookSearchCriteria withPublisher(UUID id) {
        return new BookSearchCriteria(keyword, title, author, isbn, categoryId, id, minPrice, maxPrice, inStock,
                sortBy, direction, page, size);
    }
}
