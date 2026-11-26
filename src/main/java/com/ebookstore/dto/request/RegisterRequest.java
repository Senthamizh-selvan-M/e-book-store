package com.ebookstore.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @Schema(example = "jane.doe@example.com")
        @NotBlank @Email @Size(max = 150) String email,
        @Schema(example = "Str0ngPass!", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank @Size(min = 8, max = 64) String password,
        @Schema(example = "Jane") @NotBlank @Size(max = 60) String firstName,
        @Schema(example = "Doe") @NotBlank @Size(max = 60) String lastName,
        @Schema(example = "+1-555-0100") @Size(max = 20) String phone) {
}
