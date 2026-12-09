package com.example.messaging;

import com.example.messaging.dto.AuthDtos.LoginRequest;
import com.example.messaging.dto.AuthDtos.RegisterRequest;
import com.example.messaging.dto.ChatMessageRequest;
import com.example.messaging.dto.ChatMessageResponse;
import com.example.messaging.repository.UserRepository;
import com.example.messaging.security.JwtService;
import com.example.messaging.security.WebSocketAuthChannelInterceptor;
import com.example.messaging.service.AuthService;
import com.example.messaging.service.MessageService;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class MessagingApplicationTests {

    @Autowired
    private AuthService authService;

    @Autowired
    private MessageService messageService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private WebSocketAuthChannelInterceptor webSocketAuthChannelInterceptor;

    @Test
    void registrationHashesPasswordAndLoginReturnsToken() {
        var registered = authService.register(new RegisterRequest("Alice_1", "Alice", "password123"));
        var stored = userRepository.findByUsername("alice_1").orElseThrow();

        assertThat(stored.getPasswordHash()).isNotEqualTo("password123");
        assertThat(registered.token()).isNotBlank();
        assertThat(registered.user().username()).isEqualTo("alice_1");

        var loggedIn = authService.login(new LoginRequest("ALICE_1", "password123"));
        assertThat(loggedIn.token()).isNotBlank();
        assertThat(loggedIn.user().displayName()).isEqualTo("Alice");
    }

    @Test
    void directMessagesArePersistedAndReturnedChronologically() {
        authService.register(new RegisterRequest("alice", "Alice", "password123"));
        authService.register(new RegisterRequest("bob", "Bob", "password123"));

        ChatMessageResponse first = messageService.send("alice", new ChatMessageRequest("bob", "Hello Bob"));
        ChatMessageResponse second = messageService.send("bob", new ChatMessageRequest("alice", "Hi Alice"));
        List<ChatMessageResponse> history = messageService.history("alice", "bob", 100);

        assertThat(history).extracting(ChatMessageResponse::id)
                .containsExactly(first.id(), second.id());
        assertThat(history).extracting(ChatMessageResponse::content)
                .containsExactly("Hello Bob", "Hi Alice");
    }

    @Test
    void websocketConnectTokenIsAttachedAsTheMessagePrincipal() {
        StompHeaderAccessor connect = StompHeaderAccessor.create(StompCommand.CONNECT);
        connect.setNativeHeader("Authorization", "Bearer " + jwtService.generateToken("alice"));
        connect.setLeaveMutable(true);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], connect.getMessageHeaders());

        Message<?> authenticated = webSocketAuthChannelInterceptor.preSend(message, null);
        StompHeaderAccessor result = MessageHeaderAccessor.getAccessor(authenticated, StompHeaderAccessor.class);

        assertThat(result).isNotNull();
        assertThat(result.getUser()).isNotNull();
        assertThat(result.getUser().getName()).isEqualTo("alice");
    }
}
