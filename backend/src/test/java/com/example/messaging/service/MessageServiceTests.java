package com.example.messaging.service;

import com.example.messaging.domain.AppUser;
import com.example.messaging.domain.ChatMessage;
import com.example.messaging.dto.ChatMessageRequest;
import com.example.messaging.exception.ResourceNotFoundException;
import com.example.messaging.repository.ChatMessageRepository;
import com.example.messaging.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageServiceTests {

    @Mock
    private ChatMessageRepository messageRepository;

    @Mock
    private UserRepository userRepository;

    private MessageService messageService;
    private AppUser alice;
    private AppUser bob;

    @BeforeEach
    void setUp() {
        messageService = new MessageService(messageRepository, userRepository);
        alice = new AppUser("alice", "Alice", "hash-a");
        bob = new AppUser("bob", "Bob", "hash-b");
    }

    @Test
    void sendTrimsContentAndNormalizesRecipientUsername() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(messageRepository.save(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = messageService.send(
                "alice",
                new ChatMessageRequest("  BOB  ", "  Hello from Alice  ")
        );

        ArgumentCaptor<ChatMessage> savedMessage = ArgumentCaptor.forClass(ChatMessage.class);
        verify(messageRepository).save(savedMessage.capture());
        assertThat(savedMessage.getValue().getSender()).isSameAs(alice);
        assertThat(savedMessage.getValue().getRecipient()).isSameAs(bob);
        assertThat(savedMessage.getValue().getContent()).isEqualTo("Hello from Alice");
        assertThat(response.content()).isEqualTo("Hello from Alice");
        assertThat(response.recipientUsername()).isEqualTo("bob");
    }

    @Test
    void sendRejectsAMessageToTheSender() {
        assertThatThrownBy(() -> messageService.send(
                "alice",
                new ChatMessageRequest("ALICE", "Talking to myself")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("You cannot send a message to yourself");

        verify(userRepository, never()).findByUsername(any());
        verify(messageRepository, never()).save(any());
    }

    @Test
    void sendRejectsWhitespaceOnlyContent() {
        assertThatThrownBy(() -> messageService.send(
                "alice",
                new ChatMessageRequest("bob", "   \n\t  ")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Message cannot be empty");

        verify(userRepository, never()).findByUsername(any());
        verify(messageRepository, never()).save(any());
    }

    @Test
    void sendFailsWhenSenderDoesNotExist() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> messageService.send(
                "ghost",
                new ChatMessageRequest("bob", "Boo")
        ))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User 'ghost' was not found");

        verify(userRepository, never()).findByUsername("bob");
        verify(messageRepository, never()).save(any());
    }

    @Test
    void sendFailsWhenRecipientDoesNotExist() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        when(userRepository.findByUsername("nobody")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> messageService.send(
                "alice",
                new ChatMessageRequest("nobody", "Are you there?")
        ))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User 'nobody' was not found");

        verify(messageRepository, never()).save(any());
    }

    @Test
    void historyReturnsRepositoryResultsInChronologicalOrder() {
        ChatMessage older = new ChatMessage(alice, bob, "older");
        ChatMessage newer = new ChatMessage(bob, alice, "newer");
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(messageRepository.findRecentConversation(eq("alice"), eq("bob"), any(Pageable.class)))
                .thenReturn(List.of(newer, older));

        var history = messageService.history("alice", "bob", 50);

        assertThat(history).extracting(message -> message.content())
                .containsExactly("older", "newer");
    }

    @Test
    void historyCapsTheRequestedPageSizeAtTwoHundred() {
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(messageRepository.findRecentConversation(eq("alice"), eq("bob"), any(Pageable.class)))
                .thenReturn(List.of());

        messageService.history("alice", "bob", 10_000);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(messageRepository).findRecentConversation(eq("alice"), eq("bob"), page.capture());
        assertThat(page.getValue().getPageSize()).isEqualTo(200);
        assertThat(page.getValue().getPageNumber()).isZero();
    }

    @Test
    void historyRaisesNonPositivePageSizeToOne() {
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(messageRepository.findRecentConversation(eq("alice"), eq("bob"), any(Pageable.class)))
                .thenReturn(List.of());

        messageService.history("alice", "bob", -50);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(messageRepository).findRecentConversation(eq("alice"), eq("bob"), page.capture());
        assertThat(page.getValue().getPageSize()).isEqualTo(1);
    }

    @Test
    void historyNormalizesTheOtherParticipantBeforeQuerying() {
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(messageRepository.findRecentConversation(eq("alice"), eq("bob"), any(Pageable.class)))
                .thenReturn(List.of());

        messageService.history("alice", "  BOB  ", 20);

        verify(userRepository).findByUsername("bob");
        verify(messageRepository).findRecentConversation(eq("alice"), eq("bob"), any(Pageable.class));
    }

    @Test
    void historyRejectsAnUnknownParticipant() {
        when(userRepository.findByUsername("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> messageService.history("alice", "unknown", 20))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User 'unknown' was not found");

        verify(messageRepository, never()).findRecentConversation(any(), any(), any());
    }
}
