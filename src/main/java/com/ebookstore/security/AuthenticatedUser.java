package com.ebookstore.security;

import java.util.Set;
import java.util.UUID;

/** Authenticated caller reconstructed from the validated JWT claims (no database hit per request). */
public record AuthenticatedUser(UUID id, String email, Set<String> roles) {

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }
}
