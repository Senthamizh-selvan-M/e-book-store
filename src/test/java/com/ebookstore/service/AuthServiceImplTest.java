package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ebookstore.dto.request.LoginRequest;
import com.ebookstore.dto.request.RegisterRequest;
import com.ebookstore.dto.response.AuthResponse;
import com.ebookstore.entity.Role;
import com.ebookstore.entity.User;
import com.ebookstore.enums.RoleName;
import com.ebookstore.exception.DuplicateResourceException;
import com.ebookstore.exception.UnauthorizedException;
import com.ebookstore.mapper.UserMapper;
import com.ebookstore.repository.RoleRepository;
import com.ebookstore.repository.UserRepository;
import com.ebookstore.security.JwtService;
import com.ebookstore.service.impl.AuthServiceImpl;
import com.ebookstore.testsupport.TestData;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock CustomerProvisioningService provisioningService;

    AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuthServiceImpl(userRepository, roleRepository, passwordEncoder, jwtService, new UserMapper(),
                provisioningService);
    }

    private static RegisterRequest registerRequest() {
        return new RegisterRequest(" Jane@Example.com ", "Str0ngPass!", " Jane ", " Doe ", "+1-555-0100");
    }

    @Test
    void registerCreatesCustomerWithHashedPassword() {
        when(userRepository.existsByEmailIgnoreCase("jane@example.com")).thenReturn(false);
        when(roleRepository.findByName(RoleName.CUSTOMER)).thenReturn(Optional.of(new Role(RoleName.CUSTOMER)));
        when(passwordEncoder.encode("Str0ngPass!")).thenReturn("HASHED");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token");
        when(jwtService.expiresInSeconds()).thenReturn(3600L);

        AuthResponse response = service.register(registerRequest());

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("jane@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("HASHED").isNotEqualTo("Str0ngPass!");
        assertThat(saved.getValue().getFirstName()).isEqualTo("Jane");
        verify(provisioningService).provision(saved.getValue());
        assertThat(response.accessToken()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.user().roles()).containsExactly(RoleName.CUSTOMER);
    }

    @Test
    void registerCreatesMissingCustomerRole() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(roleRepository.findByName(RoleName.CUSTOMER)).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(i -> i.getArgument(0));
        when(passwordEncoder.encode(any())).thenReturn("HASHED");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(jwtService.generateToken(any(User.class))).thenReturn("t");

        service.register(registerRequest());

        verify(roleRepository).save(any(Role.class));
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("jane@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(registerRequest())).isInstanceOf(DuplicateResourceException.class);

        verify(userRepository, never()).saveAndFlush(any());
        verify(provisioningService, never()).provision(any());
    }

    @Test
    void registerMapsConcurrentDuplicateToConflict() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(roleRepository.findByName(RoleName.CUSTOMER)).thenReturn(Optional.of(new Role(RoleName.CUSTOMER)));
        when(passwordEncoder.encode(any())).thenReturn("HASHED");
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("dup"));

        assertThatThrownBy(() -> service.register(registerRequest())).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void loginSucceedsWithValidCredentials() {
        User user = TestData.user("alice@ebookstore.com", RoleName.CUSTOMER);
        when(userRepository.findByEmailIgnoreCase("alice@ebookstore.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Customer@123", "hash")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("jwt");

        AuthResponse response = service.login(new LoginRequest("alice@ebookstore.com", "Customer@123"));

        assertThat(response.accessToken()).isEqualTo("jwt");
        assertThat(response.user().email()).isEqualTo("alice@ebookstore.com");
    }

    @Test
    void loginFailsGenericallyForUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("x@y.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("x@y.com", "pw")))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Invalid email or password");
    }

    @Test
    void loginFailsWithSameMessageForWrongPassword() {
        User user = TestData.user("alice@ebookstore.com", RoleName.CUSTOMER);
        when(userRepository.findByEmailIgnoreCase("alice@ebookstore.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("bad", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest("alice@ebookstore.com", "bad")))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Invalid email or password");
    }

    @Test
    void loginRejectsDisabledAccount() {
        User user = TestData.user("alice@ebookstore.com", RoleName.CUSTOMER);
        user.setEnabled(false);
        when(userRepository.findByEmailIgnoreCase("alice@ebookstore.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(new LoginRequest("alice@ebookstore.com", "pw")))
                .isInstanceOf(UnauthorizedException.class);
        verify(passwordEncoder, never()).matches(any(), any());
    }
}
