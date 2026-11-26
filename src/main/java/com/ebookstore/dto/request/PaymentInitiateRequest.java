package com.ebookstore.dto.request;

import com.ebookstore.enums.PaymentMethod;
import com.ebookstore.enums.SimulatedOutcome;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Payment initiation. Only the last four card digits are accepted: full card numbers and CVV are never
 * part of the contract and therefore can never be stored or logged.
 */
public record PaymentInitiateRequest(
        @NotNull UUID orderId,
        @NotNull PaymentMethod method,
        @Schema(example = "Alice Johnson") @Size(max = 120) String cardHolderName,
        @Schema(description = "Last four digits only (required for card payments); 0000 simulates a decline",
                example = "4242")
        @Pattern(regexp = "^\\d{4}$", message = "must be exactly 4 digits") String cardLastFour,
        @Schema(description = "Required for UPI payments; an id ending with @fail simulates a decline",
                example = "alice@upi")
        @Pattern(regexp = "^[A-Za-z0-9._-]{2,40}@[A-Za-z0-9]{2,20}$", message = "must look like name@bank") String upiId,
        @Schema(description = "Optional demo override of the simulated gateway result")
        SimulatedOutcome simulateOutcome) {
}
