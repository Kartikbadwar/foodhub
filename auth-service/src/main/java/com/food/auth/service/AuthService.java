package com.food.auth.service;

import com.food.auth.dto.AuthResponse;
import com.food.auth.dto.LoginRequest;
import com.food.auth.dto.RefreshRequest;
import com.food.auth.dto.RegisterRequest;
import com.food.auth.entity.RefreshToken;
import com.food.auth.entity.Role;
import com.food.auth.entity.User;
import com.food.auth.repository.RefreshTokenRepository;
import com.food.auth.repository.UserRepository;
import com.food.common.exception.BadRequestException;
import com.food.common.exception.ConflictException;
import com.food.common.exception.UnauthorizedException;
import com.food.common.security.JwtTokens;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokens jwtTokens;

    @Value("${app.jwt.access-expiration-ms:900000}")
    private long accessExpirationMs;

    @Value("${app.jwt.refresh-expiration-ms:604800000}")
    private long refreshExpirationMs;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email already registered");
        }
        Role role = req.role() == null ? Role.CUSTOMER : req.role();
        if (role == Role.ADMIN) {
            throw new BadRequestException("Cannot self-register as ADMIN");
        }
        User user = new User();
        user.setName(req.name());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(req.password()));
        user.setRole(role);
        userRepository.save(user);
        return issueTokens(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest req) {
        User user = userRepository.findByEmail(req.email().toLowerCase()).orElse(null);
        // one message for "no such user", "wrong password" and "disabled": do not reveal which accounts exist
        if (user == null || !user.isEnabled() || !passwordEncoder.matches(req.password(), user.getPassword())) {
            throw new UnauthorizedException("Invalid email or password");
        }
        return issueTokens(user);
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest req) {
        RefreshToken stored = refreshTokenRepository.findByToken(req.refreshToken())
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));
        if (stored.getExpiresAt().isBefore(Instant.now())) {
            refreshTokenRepository.delete(stored);
            throw new UnauthorizedException("Refresh token expired");
        }
        User user = stored.getUser();
        if (!user.isEnabled()) {
            throw new UnauthorizedException("Account disabled");
        }
        return issueTokens(user); // rotates the refresh token
    }

    @Transactional
    public void logout(RefreshRequest req) {
        refreshTokenRepository.deleteByToken(req.refreshToken());
    }

    private AuthResponse issueTokens(User user) {
        refreshTokenRepository.deleteByUserId(user.getId());
        refreshTokenRepository.flush();
        RefreshToken rt = new RefreshToken();
        rt.setToken(UUID.randomUUID().toString());
        rt.setUser(user);
        rt.setExpiresAt(Instant.now().plusMillis(refreshExpirationMs));
        refreshTokenRepository.save(rt);
        String access = jwtTokens.create(user.getId(), user.getEmail(), user.getRole().name(), accessExpirationMs);
        return new AuthResponse(access, rt.getToken(), "Bearer", accessExpirationMs,
                user.getId(), user.getEmail(), user.getRole().name());
    }
}
