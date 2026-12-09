package com.example.messaging.controller;

import com.example.messaging.dto.ChatMessageResponse;
import com.example.messaging.service.MessageService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/messages")
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    @GetMapping("/{otherUsername}")
    public List<ChatMessageResponse> history(
            Principal principal,
            @PathVariable String otherUsername,
            @RequestParam(defaultValue = "100") int limit
    ) {
        return messageService.history(principal.getName(), otherUsername, limit);
    }
}
