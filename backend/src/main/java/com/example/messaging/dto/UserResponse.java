package com.example.messaging.dto;

import com.example.messaging.domain.AppUser;

import java.time.Instant;

public record UserResponse(Long id, String username, String displayName, Instant createdAt) {

    public static UserResponse from(AppUser user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getDisplayName(), user.getCreatedAt());
    }
}
