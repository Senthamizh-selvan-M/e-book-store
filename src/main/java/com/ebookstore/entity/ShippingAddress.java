package com.ebookstore.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Immutable snapshot of the delivery address taken when an order is placed. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ShippingAddress {

    @Column(name = "shipping_full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "shipping_phone", nullable = false, length = 20)
    private String phone;

    @Column(name = "shipping_address_line", nullable = false, length = 255)
    private String addressLine;

    @Column(name = "shipping_city", nullable = false, length = 80)
    private String city;

    @Column(name = "shipping_state", nullable = false, length = 80)
    private String state;

    @Column(name = "shipping_postal_code", nullable = false, length = 20)
    private String postalCode;

    @Column(name = "shipping_country", nullable = false, length = 80)
    private String country;

    public static ShippingAddress from(Address a) {
        return new ShippingAddress(a.getFullName(), a.getPhone(), a.getAddressLine(), a.getCity(),
                a.getState(), a.getPostalCode(), a.getCountry());
    }
}
