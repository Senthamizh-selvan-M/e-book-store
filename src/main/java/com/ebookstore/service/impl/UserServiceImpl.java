package com.ebookstore.service.impl;

import com.ebookstore.dto.request.UpdateProfileRequest;
import com.ebookstore.dto.response.UserResponse;
import com.ebookstore.entity.User;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.UserMapper;
import com.ebookstore.repository.UserRepository;
import com.ebookstore.service.UserService;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    public UserServiceImpl(UserRepository userRepository, UserMapper userMapper) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getProfile(UUID userId) {
        return userMapper.toResponse(find(userId));
    }

    @Override
    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = find(userId);
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setPhone(request.phone());
        return userMapper.toResponse(user);
    }

    private User find(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
