package com.ebookstore.service.impl;

import com.ebookstore.dto.request.AddressRequest;
import com.ebookstore.dto.response.AddressResponse;
import com.ebookstore.entity.Address;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.AddressMapper;
import com.ebookstore.repository.AddressRepository;
import com.ebookstore.repository.UserRepository;
import com.ebookstore.service.AddressService;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddressServiceImpl implements AddressService {

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final AddressMapper mapper;

    public AddressServiceImpl(AddressRepository addressRepository, UserRepository userRepository,
                              AddressMapper mapper) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AddressResponse> getAddresses(UUID userId) {
        return addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId).stream()
                .map(mapper::toResponse).toList();
    }

    @Override
    @Transactional
    public AddressResponse addAddress(UUID userId, AddressRequest request) {
        Address address = new Address();
        address.setUser(userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found")));
        // The first address of a customer is always the default.
        boolean makeDefault = request.defaultAddress() || addressRepository.countByUserId(userId) == 0;
        if (makeDefault) {
            clearDefault(userId);
        }
        copy(request, address);
        address.setDefaultAddress(makeDefault);
        return mapper.toResponse(addressRepository.save(address));
    }

    @Override
    @Transactional
    public AddressResponse updateAddress(UUID userId, UUID addressId, AddressRequest request) {
        Address address = find(userId, addressId);
        if (request.defaultAddress() && !address.isDefaultAddress()) {
            clearDefault(userId);
        }
        copy(request, address);
        address.setDefaultAddress(request.defaultAddress() || address.isDefaultAddress());
        return mapper.toResponse(address);
    }

    @Override
    @Transactional
    public void deleteAddress(UUID userId, UUID addressId) {
        Address address = find(userId, addressId);
        boolean wasDefault = address.isDefaultAddress();
        addressRepository.delete(address);
        addressRepository.flush();
        if (wasDefault) {
            addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId).stream().findFirst()
                    .ifPresent(a -> a.setDefaultAddress(true));
        }
    }

    private Address find(UUID userId, UUID addressId) {
        return addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found"));
    }

    private void clearDefault(UUID userId) {
        addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId).stream()
                .filter(Address::isDefaultAddress).forEach(a -> a.setDefaultAddress(false));
        addressRepository.flush();
    }

    private void copy(AddressRequest r, Address a) {
        a.setFullName(r.fullName().trim());
        a.setPhone(r.phone().trim());
        a.setAddressLine(r.addressLine().trim());
        a.setCity(r.city().trim());
        a.setState(r.state().trim());
        a.setPostalCode(r.postalCode().trim());
        a.setCountry(r.country().trim());
    }
}
