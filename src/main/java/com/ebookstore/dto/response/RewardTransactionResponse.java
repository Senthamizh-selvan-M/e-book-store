package com.ebookstore.dto.response;

import com.ebookstore.enums.RewardTransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

public record RewardTransactionResponse(
        UUID id,
        RewardTransactionType type,
        @Schema(description = "Signed change; negative for REDEEM") int points,
        int balanceAfter,
        String orderNumber,
        String description,
        Instant createdAt) {
}
