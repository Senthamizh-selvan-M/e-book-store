package com.ebookstore.dto.response;

public record ShippingAddressResponse(String fullName, String phone, String addressLine, String city,
                                      String state, String postalCode, String country) {
}
