package com.ebookstore.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CheckoutRequest(
        @NotNull UUID addressId,
        @Schema(description = "Optional gift points to apply to this order", example = "50")
        @Min(0) Integer pointsToRedeem) {
}
