package com.food.auth;

import com.food.auth.dto.AuthResponse;
import com.food.auth.dto.LoginRequest;
import com.food.auth.dto.RefreshRequest;
import com.food.auth.dto.RegisterRequest;
import com.food.auth.entity.RefreshToken;
import com.food.auth.entity.Role;
import com.food.auth.entity.User;
import com.food.auth.repository.RefreshTokenRepository;
import com.food.auth.repository.UserRepository;
import com.food.auth.service.AuthService;
import com.food.common.exception.BadRequestException;
import com.food.common.exception.ConflictException;
import com.food.common.exception.UnauthorizedException;
import com.food.common.security.JwtTokens;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private JwtTokens jwt;
    private AuthService service;

    @BeforeEach
    void setUp() {
        jwt = new JwtTokens(Encoders.BASE64.encode(Jwts.SIG.HS256.key().build().getEncoded()));
        service = new AuthService(users, tokens, encoder, jwt);
        ReflectionTestUtils.setField(service, "accessExpirationMs", 900_000L);
        ReflectionTestUtils.setField(service, "refreshExpirationMs", 604_800_000L);
        when(users.save(any(User.class))).thenAnswer(i -> {
            User u = i.getArgument(0);
            u.setId(1L);
            return u;
        });
    }

    private User user(boolean enabled) {
        User u = new User();
        u.setId(1L);
        u.setName("Asha");
        u.setEmail("asha@x.com");
        u.setPassword(encoder.encode("Password@123"));
        u.setRole(Role.CUSTOMER);
        u.setEnabled(enabled);
        return u;
    }

    @Test
    void wrongPasswordUnknownUserAndDisabledUserGetTheSameError() {
        when(users.findByEmail("asha@x.com")).thenReturn(Optional.of(user(true)));
        when(users.findByEmail("off@x.com")).thenReturn(Optional.of(user(false)));
        when(users.findByEmail("nobody@x.com")).thenReturn(Optional.empty());

        String a = assertThrows(UnauthorizedException.class, () -> service.login(new LoginRequest("asha@x.com", "wrong"))).getMessage();
        String b = assertThrows(UnauthorizedException.class, () -> service.login(new LoginRequest("off@x.com", "Password@123"))).getMessage();
        String c = assertThrows(UnauthorizedException.class, () -> service.login(new LoginRequest("nobody@x.com", "x"))).getMessage();
        assertEquals(a, b);
        assertEquals(b, c);
    }

    @Test
    void expiredRefreshTokenIsDeletedAndRejected() {
        RefreshToken stored = new RefreshToken();
        stored.setToken("old-token");
        stored.setUser(user(true));
        stored.setExpiresAt(Instant.now().minusSeconds(5));
        when(tokens.findByToken("old-token")).thenReturn(Optional.of(stored));

        assertThrows(UnauthorizedException.class, () -> service.refresh(new RefreshRequest("old-token")));
        verify(tokens).delete(stored);
    }

    @Test
    void disabledUserCannotRefresh() {
        RefreshToken stored = new RefreshToken();
        stored.setUser(user(false));
        stored.setExpiresAt(Instant.now().plusSeconds(600));
        when(tokens.findByToken("t")).thenReturn(Optional.of(stored));
        assertThrows(UnauthorizedException.class, () -> service.refresh(new RefreshRequest("t")));
    }

    private static String anyString() { return org.mockito.ArgumentMatchers.anyString(); }
}
