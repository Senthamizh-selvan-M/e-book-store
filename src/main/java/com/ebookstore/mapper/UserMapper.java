package com.ebookstore.mapper;

import com.ebookstore.dto.response.UserResponse;
import com.ebookstore.entity.Role;
import com.ebookstore.entity.User;
import com.ebookstore.enums.RoleName;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserResponse toResponse(User u) {
        List<RoleName> roles = u.getRoles().stream().map(Role::getName).sorted(Comparator.naturalOrder()).toList();
        return new UserResponse(u.getId(), u.getEmail(), u.getFirstName(), u.getLastName(), u.getPhone(), roles,
                u.getCreatedAt());
    }
}
