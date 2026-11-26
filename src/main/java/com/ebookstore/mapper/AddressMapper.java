package com.ebookstore.mapper;

import com.ebookstore.dto.response.AddressResponse;
import com.ebookstore.entity.Address;
import org.springframework.stereotype.Component;

@Component
public class AddressMapper {

    public AddressResponse toResponse(Address a) {
        return new AddressResponse(a.getId(), a.getFullName(), a.getPhone(), a.getAddressLine(), a.getCity(),
                a.getState(), a.getPostalCode(), a.getCountry(), a.isDefaultAddress());
    }
}
