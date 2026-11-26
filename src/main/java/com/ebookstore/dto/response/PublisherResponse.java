package com.ebookstore.dto.response;

import java.util.UUID;

public record PublisherResponse(UUID id, String name, String description, String website) {
}
