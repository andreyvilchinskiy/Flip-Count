package com.flipcount.service;

import com.flipcount.dto.AuthRequest;
import com.flipcount.dto.LoginRequest;
import com.flipcount.dto.RegisterRequest;
import com.flipcount.entity.User;
import com.flipcount.repository.UserRepository;
import com.flipcount.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository users;
    @Mock private PasswordEncoder encoder;
    @Mock private JwtService jwt;
    @InjectMocks private AuthService authService;

    @Test
    void register_SavesUser() {
        RegisterRequest req = new RegisterRequest();
        req.setNickname("nick");
        req.setEmail("new@test.com");
        req.setPassword("pass123");

        when(users.existsByEmail("new@test.com")).thenReturn(false);
        when(users.existsByNickname("nick")).thenReturn(false);
        when(encoder.encode("pass123")).thenReturn("encoded");
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        authService.register(req);

        verify(users).save(any(User.class));
    }

    @Test
    void register_EmailExists_ThrowsException() {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("exists@test.com");

        when(users.existsByEmail("exists@test.com")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> authService.register(req));
        verify(users, never()).save(any());
    }

    @Test
    void register_NicknameExists_ThrowsException() {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("new@test.com");
        req.setNickname("nick");

        when(users.existsByEmail("new@test.com")).thenReturn(false);
        when(users.existsByNickname("nick")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> authService.register(req));
        verify(users, never()).save(any());
    }

    @Test
    void login_ValidCredentials_ReturnsToken() {
        LoginRequest req = new LoginRequest();
        req.setEmail("u@u.com");
        req.setPassword("pass");

        User user = User.builder()
                .email("u@u.com")
                .nickname("nick")
                .password("encoded")
                .build();

        when(users.findByEmail("u@u.com")).thenReturn(Optional.of(user));
        when(encoder.matches("pass", "encoded")).thenReturn(true);
        when(jwt.generateToken("u@u.com")).thenReturn("jwt-token");

        AuthRequest result = authService.login(req);

        assertEquals("jwt-token", result.getToken());
        assertEquals("nick", result.getNickname());
        assertEquals("u@u.com", result.getEmail());
    }

    @Test
    void login_WrongPassword_ThrowsException() {
        LoginRequest req = new LoginRequest();
        req.setEmail("u@u.com");
        req.setPassword("wrong");

        User user = User.builder()
                .email("u@u.com")
                .password("encoded")
                .build();

        when(users.findByEmail("u@u.com")).thenReturn(Optional.of(user));
        when(encoder.matches("wrong", "encoded")).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> authService.login(req));
    }

    @Test
    void login_UserNotFound_ThrowsException() {
        LoginRequest req = new LoginRequest();
        req.setEmail("no@test.com");

        when(users.findByEmail("no@test.com")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> authService.login(req));
    }

    @Test
    void me_ReturnsUserData() {
        User user = User.builder()
                .email("u@u.com")
                .nickname("nick")
                .build();

        when(users.findByEmail("u@u.com")).thenReturn(Optional.of(user));

        AuthRequest result = authService.me("u@u.com");

        assertNull(result.getToken());
        assertEquals("nick", result.getNickname());
        assertEquals("u@u.com", result.getEmail());
    }

    @Test
    void me_UserNotFound_ThrowsException() {
        when(users.findByEmail("no@test.com")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> authService.me("no@test.com"));
    }
}