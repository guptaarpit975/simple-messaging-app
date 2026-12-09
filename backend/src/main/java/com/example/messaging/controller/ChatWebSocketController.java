package com.example.messaging.controller;

import com.example.messaging.dto.ChatMessageRequest;
import com.example.messaging.dto.ChatMessageResponse;
import com.example.messaging.service.MessageService;
import jakarta.validation.Valid;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class ChatWebSocketController {

    private final MessageService messageService;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatWebSocketController(MessageService messageService, SimpMessagingTemplate messagingTemplate) {
        this.messageService = messageService;
        this.messagingTemplate = messagingTemplate;
    }

    @MessageMapping("/chat.send")
    public void send(Principal principal, @Valid @Payload ChatMessageRequest request) {
        ChatMessageResponse message = messageService.send(principal.getName(), request);
        messagingTemplate.convertAndSendToUser(message.senderUsername(), "/queue/messages", message);
        messagingTemplate.convertAndSendToUser(message.recipientUsername(), "/queue/messages", message);
    }
}
