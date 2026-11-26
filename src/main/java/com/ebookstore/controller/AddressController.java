package com.ebookstore.controller;

import com.ebookstore.dto.request.AddressRequest;
import com.ebookstore.dto.response.AddressResponse;
import com.ebookstore.security.AuthenticatedUser;
import com.ebookstore.service.AddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/addresses")
@Tag(name = "Addresses", description = "Delivery addresses")
public class AddressController {

    private final AddressService addressService;

    public AddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @Operation(summary = "List saved delivery addresses (default first)")
    @GetMapping
    public List<AddressResponse> getAddresses(@AuthenticationPrincipal AuthenticatedUser user) {
        return addressService.getAddresses(user.id());
    }

    @Operation(summary = "Add a delivery address",
            description = "The first address is always the default. Setting defaultAddress=true unsets the previous default.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse addAddress(@AuthenticationPrincipal AuthenticatedUser user,
                                      @Valid @RequestBody AddressRequest request) {
        return addressService.addAddress(user.id(), request);
    }

    @Operation(summary = "Update a delivery address")
    @PutMapping("/{addressId}")
    public AddressResponse updateAddress(@AuthenticationPrincipal AuthenticatedUser user,
                                         @PathVariable UUID addressId, @Valid @RequestBody AddressRequest request) {
        return addressService.updateAddress(user.id(), addressId, request);
    }

    @Operation(summary = "Delete a delivery address")
    @DeleteMapping("/{addressId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID addressId) {
        addressService.deleteAddress(user.id(), addressId);
    }
}
