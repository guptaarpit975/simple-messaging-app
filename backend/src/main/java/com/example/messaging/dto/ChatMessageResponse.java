package com.example.messaging.dto;

import com.example.messaging.domain.ChatMessage;

import java.time.Instant;

public record ChatMessageResponse(
        Long id,
        String senderUsername,
        String senderDisplayName,
        String recipientUsername,
        String recipientDisplayName,
        String content,
        Instant sentAt
) {

    public static ChatMessageResponse from(ChatMessage message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getSender().getUsername(),
                message.getSender().getDisplayName(),
                message.getRecipient().getUsername(),
                message.getRecipient().getDisplayName(),
                message.getContent(),
                message.getSentAt()
        );
    }
}
