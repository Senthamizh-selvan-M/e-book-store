package com.ebookstore.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @Schema(example = "alice@ebookstore.com") @NotBlank @Email String email,
        @Schema(example = "Customer@123", accessMode = Schema.AccessMode.WRITE_ONLY) @NotBlank String password) {
}
