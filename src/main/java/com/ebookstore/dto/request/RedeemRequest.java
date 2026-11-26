package com.ebookstore.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record RedeemRequest(
        @NotNull UUID orderId,
        @NotNull @Positive Integer points) {
}
