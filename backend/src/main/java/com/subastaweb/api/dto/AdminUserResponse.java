package com.subastaweb.api.dto;

import com.subastaweb.domain.User;
import java.time.Instant;

/** T4-14: usuario visto por un ADMIN. Sin contraseña ni hash ni ningún dato de credenciales. */
public record AdminUserResponse(Long id, String fullName, String email, String role, Instant createdAt) {

    public static AdminUserResponse from(User user) {
        return new AdminUserResponse(user.getId(), user.getFullName(), user.getEmail(),
                user.getRole().name(), user.getCreatedAt());
    }
}
