package com.example.messaging.service;

import com.example.messaging.domain.AppUser;
import com.example.messaging.exception.ResourceNotFoundException;
import com.example.messaging.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTests {

    @Mock
    private UserRepository userRepository;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository);
    }

    @Test
    void currentUserMapsPersistedUserToPublicResponse() {
        AppUser alice = new AppUser("alice", "Alice Smith", "private-password-hash");
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));

        var response = userService.currentUser("alice");

        assertThat(response.username()).isEqualTo("alice");
        assertThat(response.displayName()).isEqualTo("Alice Smith");
    }

    @Test
    void currentUserRejectsUnknownUsername() {
        when(userRepository.findByUsername("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.currentUser("unknown"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found");
    }

    @Test
    void listOtherUsersDelegatesExclusionAndSortToRepository() {
        AppUser bob = new AppUser("bob", "Bob", "hash-b");
        AppUser carol = new AppUser("carol", "Carol", "hash-c");
        when(userRepository.findByUsernameNotOrderByDisplayNameAsc("alice"))
                .thenReturn(List.of(bob, carol));

        var responses = userService.listOtherUsers("alice");

        verify(userRepository).findByUsernameNotOrderByDisplayNameAsc("alice");
        assertThat(responses).extracting(user -> user.username())
                .containsExactly("bob", "carol");
        assertThat(responses).extracting(user -> user.displayName())
                .containsExactly("Bob", "Carol");
    }

    @Test
    void listOtherUsersReturnsEmptyListWhenNoContactsExist() {
        when(userRepository.findByUsernameNotOrderByDisplayNameAsc("only_user"))
                .thenReturn(List.of());

        assertThat(userService.listOtherUsers("only_user")).isEmpty();
    }
}
