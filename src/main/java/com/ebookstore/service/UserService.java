package com.ebookstore.service;

import com.ebookstore.dto.request.UpdateProfileRequest;
import com.ebookstore.dto.response.UserResponse;
import java.util.UUID;

public interface UserService {

    UserResponse getProfile(UUID userId);

    UserResponse updateProfile(UUID userId, UpdateProfileRequest request);
}
