package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.ebookstore.dto.request.AddressRequest;
import com.ebookstore.dto.response.AddressResponse;
import com.ebookstore.entity.Address;
import com.ebookstore.entity.User;
import com.ebookstore.enums.RoleName;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.AddressMapper;
import com.ebookstore.repository.AddressRepository;
import com.ebookstore.repository.UserRepository;
import com.ebookstore.service.impl.AddressServiceImpl;
import com.ebookstore.testsupport.TestData;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AddressServiceImplTest {

    @Mock AddressRepository addressRepository;
    @Mock UserRepository userRepository;

    private AddressServiceImpl service;
    private User user;
    private final List<Address> store = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new AddressServiceImpl(addressRepository, userRepository, new AddressMapper());
        user = TestData.user("a@b.com", RoleName.CUSTOMER);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(user.getId()))
                .thenAnswer(i -> new ArrayList<>(store));
        when(addressRepository.countByUserId(user.getId())).thenAnswer(i -> (long) store.size());
        when(addressRepository.save(any(Address.class))).thenAnswer(i -> {
            Address a = i.getArgument(0);
            a.setId(UUID.randomUUID());
            store.add(a);
            return a;
        });
        when(addressRepository.findByIdAndUserId(any(), any())).thenAnswer(i -> store.stream()
                .filter(a -> a.getId().equals(i.getArgument(0))).findFirst());
    }

    private AddressRequest request(String name, boolean isDefault) {
        return new AddressRequest(" " + name + " ", "555-0100", "1 Main St", "Austin", "TX", "78701", "USA",
                isDefault);
    }

    @Test
    void firstAddressBecomesDefault() {
        AddressResponse r = service.addAddress(user.getId(), request("Alice", false));
        assertThat(r.defaultAddress()).isTrue();
        assertThat(r.fullName()).isEqualTo("Alice");
    }

    @Test
    void newDefaultReplacesPreviousDefault() {
        service.addAddress(user.getId(), request("Alice", false));
        service.addAddress(user.getId(), request("Bob", true));
        assertThat(store).filteredOn(Address::isDefaultAddress).hasSize(1)
                .first().extracting(Address::getFullName).isEqualTo("Bob");
    }

    @Test
    void secondNonDefaultAddressKeepsExistingDefault() {
        service.addAddress(user.getId(), request("Alice", false));
        AddressResponse second = service.addAddress(user.getId(), request("Bob", false));
        assertThat(second.defaultAddress()).isFalse();
        assertThat(service.getAddresses(user.getId())).hasSize(2);
    }

    @Test
    void addAddressForUnknownUserFails() {
        UUID id = UUID.randomUUID();
        when(userRepository.findById(id)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.addAddress(id, request("A", false)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateAddressCanPromoteToDefault() {
        service.addAddress(user.getId(), request("Alice", false));
        Address second = store.get(store.size() - 1);
        AddressResponse bob = service.addAddress(user.getId(), request("Bob", false));

        AddressResponse updated = service.updateAddress(user.getId(), bob.id(), request("Bobby", true));

        assertThat(updated.fullName()).isEqualTo("Bobby");
        assertThat(updated.defaultAddress()).isTrue();
        assertThat(second.isDefaultAddress()).isFalse();
    }

    @Test
    void updateKeepsDefaultFlagWhenNotRequested() {
        AddressResponse a = service.addAddress(user.getId(), request("Alice", false));
        assertThat(service.updateAddress(user.getId(), a.id(), request("Alice 2", false)).defaultAddress()).isTrue();
    }

    @Test
    void updateOrDeleteOfForeignAddressIsNotFound() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> service.updateAddress(user.getId(), id, request("A", false)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.deleteAddress(user.getId(), id))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deletingDefaultPromotesNextAddress() {
        AddressResponse first = service.addAddress(user.getId(), request("Alice", false));
        service.addAddress(user.getId(), request("Bob", false));
        org.mockito.Mockito.doAnswer(i -> store.remove(i.<Address>getArgument(0))).when(addressRepository)
                .delete(any(Address.class));

        service.deleteAddress(user.getId(), first.id());

        assertThat(store).hasSize(1);
        assertThat(store.get(0).isDefaultAddress()).isTrue();
    }

    @Test
    void deletingNonDefaultLeavesDefaultAlone() {
        service.addAddress(user.getId(), request("Alice", false));
        AddressResponse second = service.addAddress(user.getId(), request("Bob", false));
        org.mockito.Mockito.doAnswer(i -> store.remove(i.<Address>getArgument(0))).when(addressRepository)
                .delete(any(Address.class));

        service.deleteAddress(user.getId(), second.id());

        assertThat(store).hasSize(1);
        assertThat(store.get(0).isDefaultAddress()).isTrue();
    }
}
