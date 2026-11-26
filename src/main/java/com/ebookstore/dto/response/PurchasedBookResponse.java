package com.ebookstore.dto.response;

import java.time.Instant;

public record PurchasedBookResponse(BookResponse book, long timesPurchased, Instant lastPurchasedAt) {
}
