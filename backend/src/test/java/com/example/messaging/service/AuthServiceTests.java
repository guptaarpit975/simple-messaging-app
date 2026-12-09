package com.example.messaging.service;

import com.example.messaging.domain.AppUser;
import com.example.messaging.dto.AuthDtos.LoginRequest;
import com.example.messaging.dto.AuthDtos.RegisterRequest;
import com.example.messaging.repository.UserRepository;
import com.example.messaging.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTests {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    private JwtService jwtService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(
                "auth-service-test-secret-with-more-than-thirty-two-characters",
                60_000
        );
        authService = new AuthService(
                userRepository,
                passwordEncoder,
                authenticationManager,
                jwtService
        );
    }

    @Test
    void registerNormalizesUsernameAndTrimsDisplayName() {
        when(userRepository.existsByUsername("alice_7")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encoded-password");
        when(userRepository.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = authService.register(
                new RegisterRequest("  Alice_7  ", "  Alice Cooper  ", "password123")
        );

        ArgumentCaptor<AppUser> savedUser = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(savedUser.capture());
        assertThat(savedUser.getValue().getUsername()).isEqualTo("alice_7");
        assertThat(savedUser.getValue().getDisplayName()).isEqualTo("Alice Cooper");
        assertThat(savedUser.getValue().getPasswordHash()).isEqualTo("encoded-password");
        assertThat(result.token()).isNotBlank();
        assertThat(jwtService.extractUsername(result.token())).isEqualTo("alice_7");
        assertThat(result.user().username()).isEqualTo("alice_7");
    }

    @Test
    void registerHashesThePasswordBeforeSaving() {
        when(userRepository.existsByUsername("bruno")).thenReturn(false);
        when(passwordEncoder.encode("a-plain-password")).thenReturn("a-bcrypt-hash");
        when(userRepository.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.register(new RegisterRequest("bruno", "Bruno", "a-plain-password"));

        verify(passwordEncoder).encode("a-plain-password");
        ArgumentCaptor<AppUser> savedUser = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(savedUser.capture());
        assertThat(savedUser.getValue().getPasswordHash())
                .isEqualTo("a-bcrypt-hash")
                .doesNotContain("plain");
    }

    @Test
    void registerRejectsAnExistingUsernameBeforeHashing() {
        when(userRepository.existsByUsername("existing_user")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Existing_User", "Existing", "password123")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Username is already taken");

        verify(passwordEncoder, never()).encode(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginNormalizesUsernameBeforeAuthentication() {
        AppUser storedUser = new AppUser("alice", "Alice", "encoded");
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(storedUser));

        var result = authService.login(new LoginRequest("  ALICE  ", "password123"));

        ArgumentCaptor<UsernamePasswordAuthenticationToken> authentication =
                ArgumentCaptor.forClass(UsernamePasswordAuthenticationToken.class);
        verify(authenticationManager).authenticate(authentication.capture());
        assertThat(authentication.getValue().getName()).isEqualTo("alice");
        assertThat(authentication.getValue().getCredentials()).isEqualTo("password123");
        assertThat(jwtService.extractUsername(result.token())).isEqualTo("alice");
        assertThat(result.user().displayName()).isEqualTo("Alice");
    }

    @Test
    void loginReturnsThePersistedUserProfile() {
        AppUser storedUser = new AppUser("carol", "Carol Danvers", "encoded");
        when(userRepository.findByUsername("carol")).thenReturn(Optional.of(storedUser));

        var result = authService.login(new LoginRequest("carol", "password123"));

        assertThat(result.user().username()).isEqualTo("carol");
        assertThat(result.user().displayName()).isEqualTo("Carol Danvers");
        assertThat(jwtService.extractUsername(result.token())).isEqualTo("carol");
    }

    @Test
    void loginFailsWhenAuthenticationSucceededButUserWasRemoved() {
        when(userRepository.findByUsername("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("missing", "password123")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid username or password");

        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
    }
}
