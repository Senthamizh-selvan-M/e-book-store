package com.ebookstore.service;

import com.ebookstore.dto.request.AddressRequest;
import com.ebookstore.dto.response.AddressResponse;
import java.util.List;
import java.util.UUID;

public interface AddressService {

    List<AddressResponse> getAddresses(UUID userId);

    AddressResponse addAddress(UUID userId, AddressRequest request);

    AddressResponse updateAddress(UUID userId, UUID addressId, AddressRequest request);

    void deleteAddress(UUID userId, UUID addressId);
}
