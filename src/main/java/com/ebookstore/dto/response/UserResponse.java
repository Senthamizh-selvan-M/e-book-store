package com.ebookstore.dto.response;

import com.ebookstore.enums.RoleName;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserResponse(UUID id, String email, String firstName, String lastName, String phone,
                           List<RoleName> roles, Instant createdAt) {
}
