package com.ebookstore.dto.response;

import java.util.UUID;

public record AddressResponse(UUID id, String fullName, String phone, String addressLine, String city,
                              String state, String postalCode, String country, boolean defaultAddress) {
}
