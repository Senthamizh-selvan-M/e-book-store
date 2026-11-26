package com.ebookstore.repository;

import java.time.Instant;
import java.util.UUID;

/** Aggregated purchase statistics of one book for one customer. */
public record PurchasedBookStat(UUID bookId, Long timesPurchased, Instant lastPurchasedAt) {
}
