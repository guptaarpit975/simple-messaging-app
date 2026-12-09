package com.example.messaging.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.GenericMessage;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebSocketAuthChannelInterceptorTests {

    private static final String SECRET = "websocket-test-secret-with-at-least-thirty-two-chars";

    private JwtService jwtService;
    private WebSocketAuthChannelInterceptor interceptor;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(SECRET, 60_000);
        interceptor = new WebSocketAuthChannelInterceptor(jwtService);
    }

    @Test
    void connectFrameWithValidBearerTokenReceivesPrincipal() {
        String token = jwtService.generateToken("alice");
        Message<byte[]> connect = stompMessage(StompCommand.CONNECT, "Bearer " + token);

        Message<?> result = interceptor.preSend(connect, null);

        StompHeaderAccessor headers = MessageHeaderAccessor.getAccessor(result, StompHeaderAccessor.class);
        assertThat(headers).isNotNull();
        assertThat(headers.getUser()).isNotNull();
        assertThat(headers.getUser().getName()).isEqualTo("alice");
        assertThat(headers.getUser()).isInstanceOf(Authentication.class);
        Authentication authentication = (Authentication) headers.getUser();
        assertThat(authentication.getAuthorities())
                .extracting(authority -> authority.getAuthority())
                .containsExactly("ROLE_USER");
    }

    @Test
    void connectFrameWithoutAuthorizationHeaderIsRejected() {
        Message<byte[]> connect = stompMessage(StompCommand.CONNECT, null);

        assertThatThrownBy(() -> interceptor.preSend(connect, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Missing WebSocket authorization token");
    }

    @Test
    void connectFrameWithNonBearerAuthorizationIsRejected() {
        Message<byte[]> connect = stompMessage(StompCommand.CONNECT, "Basic abc123");

        assertThatThrownBy(() -> interceptor.preSend(connect, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Missing WebSocket authorization token");
    }

    @Test
    void connectFrameWithTamperedTokenIsRejected() {
        String token = jwtService.generateToken("alice") + "tampered";
        Message<byte[]> connect = stompMessage(StompCommand.CONNECT, "Bearer " + token);

        assertThatThrownBy(() -> interceptor.preSend(connect, null))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void nonConnectStompFramePassesThroughUnchanged() {
        Message<byte[]> send = stompMessage(StompCommand.SEND, null);

        Message<?> result = interceptor.preSend(send, null);

        assertThat(result).isSameAs(send);
        StompHeaderAccessor headers = MessageHeaderAccessor.getAccessor(result, StompHeaderAccessor.class);
        assertThat(headers).isNotNull();
        assertThat(headers.getUser()).isNull();
    }

    @Test
    void messageWithoutStompAccessorPassesThroughUnchanged() {
        Message<String> message = new GenericMessage<>("plain application message");

        Message<?> result = interceptor.preSend(message, null);

        assertThat(result).isSameAs(message);
    }

    private Message<byte[]> stompMessage(StompCommand command, String authorization) {
        StompHeaderAccessor headers = StompHeaderAccessor.create(command);
        if (authorization != null) {
            headers.setNativeHeader("Authorization", authorization);
        }
        headers.setLeaveMutable(true);
        return MessageBuilder.createMessage(
                command.name().getBytes(StandardCharsets.UTF_8),
                headers.getMessageHeaders()
        );
    }
}
