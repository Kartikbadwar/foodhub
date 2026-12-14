package com.food.common;

import com.food.common.security.JwtTokens;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokensTest {

    private String secret;

    @BeforeEach
    void setUp() {
        secret = Encoders.BASE64.encode(Jwts.SIG.HS256.key().build().getEncoded());
    }

    @Test
    void tokenCarriesUserIdEmailAndRole() {
        JwtTokens tokens = new JwtTokens(secret);
        Claims claims = tokens.parse(tokens.create(7L, "a@b.com", "CUSTOMER", 60_000));
        assertEquals("7", claims.getSubject());
        assertEquals("a@b.com", claims.get("email", String.class));
        assertEquals("CUSTOMER", claims.get("role", String.class));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtTokens tokens = new JwtTokens(secret);
        String token = tokens.create(7L, "a@b.com", "CUSTOMER", -1000);
        assertThrows(JwtException.class, () -> tokens.parse(token));
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtTokens tokens = new JwtTokens(secret);
        String token = tokens.create(7L, "a@b.com", "CUSTOMER", 60_000);
        assertThrows(JwtException.class, () -> tokens.parse(token.substring(0, token.length() - 3) + "abc"));
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String other = Encoders.BASE64.encode(Jwts.SIG.HS256.key().build().getEncoded());
        String token = new JwtTokens(other).create(7L, "a@b.com", "ADMIN", 60_000);
        assertThrows(JwtException.class, () -> new JwtTokens(secret).parse(token));
    }
}
