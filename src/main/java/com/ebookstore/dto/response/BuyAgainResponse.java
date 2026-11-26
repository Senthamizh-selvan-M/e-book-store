package com.ebookstore.dto.response;

import java.util.List;
import java.util.UUID;

public record BuyAgainResponse(CartResponse cart, List<UUID> addedBookIds, List<SkippedItem> skipped) {

    public record SkippedItem(UUID bookId, String title, String reason) {
    }
}
