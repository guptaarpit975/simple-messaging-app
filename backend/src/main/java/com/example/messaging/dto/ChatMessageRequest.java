package com.example.messaging.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatMessageRequest(
        @NotBlank String recipientUsername,
        @NotBlank @Size(max = 2000) String content
) {
}
