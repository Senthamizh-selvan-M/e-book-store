package com.ebookstore.service;

import com.ebookstore.dto.request.LoginRequest;
import com.ebookstore.dto.request.RegisterRequest;
import com.ebookstore.dto.response.AuthResponse;

public interface AuthService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);
}
