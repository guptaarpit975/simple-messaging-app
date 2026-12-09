package com.example.messaging.service;

import com.example.messaging.domain.AppUser;
import com.example.messaging.domain.ChatMessage;
import com.example.messaging.dto.ChatMessageRequest;
import com.example.messaging.dto.ChatMessageResponse;
import com.example.messaging.exception.ResourceNotFoundException;
import com.example.messaging.repository.ChatMessageRepository;
import com.example.messaging.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

@Service
public class MessageService {

    private final ChatMessageRepository messageRepository;
    private final UserRepository userRepository;

    public MessageService(ChatMessageRepository messageRepository, UserRepository userRepository) {
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ChatMessageResponse send(String senderUsername, ChatMessageRequest request) {
        String recipientUsername = request.recipientUsername().trim().toLowerCase(Locale.ROOT);
        if (senderUsername.equals(recipientUsername)) {
            throw new IllegalArgumentException("You cannot send a message to yourself");
        }

        String content = request.content().trim();
        if (content.isEmpty()) {
            throw new IllegalArgumentException("Message cannot be empty");
        }

        AppUser sender = findUser(senderUsername);
        AppUser recipient = findUser(recipientUsername);
        ChatMessage message = messageRepository.save(new ChatMessage(sender, recipient, content));
        return ChatMessageResponse.from(message);
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> history(String username, String otherUsername, int requestedLimit) {
        String normalizedOther = otherUsername.trim().toLowerCase(Locale.ROOT);
        findUser(normalizedOther);
        int limit = Math.min(Math.max(requestedLimit, 1), 200);

        List<ChatMessageResponse> messages = new ArrayList<>(
                messageRepository.findRecentConversation(
                                username,
                                normalizedOther,
                                PageRequest.of(0, limit)
                        ).stream()
                        .map(ChatMessageResponse::from)
                        .toList()
        );
        Collections.reverse(messages);
        return messages;
    }

    private AppUser findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User '" + username + "' was not found"));
    }
}
