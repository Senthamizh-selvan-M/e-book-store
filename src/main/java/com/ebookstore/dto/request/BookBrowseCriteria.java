package com.ebookstore.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

/** Query parameters of the browse-by-category and browse-by-publisher endpoints. */
public record BookBrowseCriteria(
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

    public BookSearchCriteria toSearchCriteria() {
        return new BookSearchCriteria(null, null, null, null, null, null, minPrice, maxPrice, inStock, sortBy,
                direction, page, size);
    }
}
