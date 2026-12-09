package com.example.messaging.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank
            @Pattern(
                    regexp = "^[a-zA-Z0-9_]{3,40}$",
                    message = "must be 3-40 characters and contain only letters, numbers, or underscores"
            )
            String username,

            @NotBlank
            @Size(min = 2, max = 80)
            String displayName,

            @NotBlank
            @Size(min = 8, max = 72)
            String password
    ) {
    }

    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {
    }

    public record AuthResponse(String token, UserResponse user) {
    }
}
