package com.ebookstore.service.impl;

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
import com.ebookstore.service.AuthService;
import com.ebookstore.service.CustomerProvisioningService;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);
    private static final String BAD_CREDENTIALS = "Invalid email or password";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final CustomerProvisioningService provisioningService;

    public AuthServiceImpl(UserRepository userRepository, RoleRepository roleRepository,
                           PasswordEncoder passwordEncoder, JwtService jwtService, UserMapper userMapper,
                           CustomerProvisioningService provisioningService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.provisioningService = provisioningService;
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }
        Role customerRole = roleRepository.findByName(RoleName.CUSTOMER)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.CUSTOMER)));

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setPhone(request.phone());
        user.getRoles().add(customerRole);
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Concurrent registration with the same email: the unique index is the final arbiter.
            throw new DuplicateResourceException("An account with this email already exists");
        }
        provisioningService.provision(user);
        log.info("Customer registered userId={}", user.getId());
        return toAuthResponse(user);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new UnauthorizedException(BAD_CREDENTIALS));
        if (!user.isEnabled() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("Failed login attempt userId={}", user.getId());
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }
        log.info("Login successful userId={}", user.getId());
        return toAuthResponse(user);
    }

    private AuthResponse toAuthResponse(User user) {
        return new AuthResponse(jwtService.generateToken(user), "Bearer", jwtService.expiresInSeconds(),
                userMapper.toResponse(user));
    }
}
