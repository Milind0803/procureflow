package com.procureflow.security;

import com.procureflow.common.AppProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final SecretKey key;
    private final Duration ttl;

    public JwtService(AppProperties props) {
        // Fails at start-up if the secret is shorter than 256 bits.
        this.key = Keys.hmacShaKeyFor(props.jwt().secret().getBytes(StandardCharsets.UTF_8));
        this.ttl = Duration.ofMinutes(props.jwt().accessMinutes());
    }

    public String issue(Long userId) {
        Instant now = Instant.now();
        return Jwts.builder().issuer("procureflow").subject(String.valueOf(userId))
                .issuedAt(Date.from(now)).expiration(Date.from(now.plus(ttl))).signWith(key).compact();
    }

    /** Returns the user id, or throws JwtException when the signature, issuer or expiry is wrong. */
    public Long verify(String token) {
        return Long.valueOf(Jwts.parser().verifyWith(key).requireIssuer("procureflow").build()
                .parseSignedClaims(token).getPayload().getSubject());
    }
}
