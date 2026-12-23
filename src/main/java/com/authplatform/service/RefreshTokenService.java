package com.authplatform.service;

import com.authplatform.exception.RefreshTokenReuseException;
import com.authplatform.model.RefreshToken;
import com.authplatform.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private final RefreshTokenRepository repository;
    private final RefreshTokenReuseHandler reuseHandler;
    private final long tokenTtlMs;
    private final long reuseGraceMs;

    public RefreshTokenService(RefreshTokenRepository repository,
                               RefreshTokenReuseHandler reuseHandler,
                               @Value("${app.refresh-token.ttl-ms:604800000}") long tokenTtlMs,
                               @Value("${app.refresh-token.reuse-grace-ms:10000}") long reuseGraceMs) {
        this.repository = repository;
        this.reuseHandler = reuseHandler;
        this.tokenTtlMs = tokenTtlMs;
        this.reuseGraceMs = reuseGraceMs;
    }

    public String createToken(Long userId) {
        String rawToken = UUID.randomUUID().toString();
        String tokenHash = sha256(rawToken);
        repository.save(new RefreshToken(tokenHash, userId, Instant.now().plusMillis(tokenTtlMs)));
        return rawToken;
    }

    @Transactional(noRollbackFor = RefreshTokenReuseException.class)
    public RefreshToken validateAndRotate(String rawToken) {
        String tokenHash = sha256(rawToken);
        RefreshToken existing = repository.findByToken(tokenHash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

        if (existing.wasRotatedWithin(reuseGraceMs)) {
            // Usually a parallel request from the same client that lost the race. It gets no tokens,
            // so a thief gains nothing here; any replay after the window still revokes the family.
            log.info("Refresh-token replay inside the grace window for userId={}; rejected with 409",
                    existing.getUserId());
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Refresh already in progress");
        }
        if (existing.isRevoked()) {
            // A revoked token was replayed (already rotated away or logged out). Treat as theft:
            // revoke the user's entire active token family, then reject. noRollbackFor
            // commits the revocation although this request ends in 401.
            reuseHandler.revokeFamily(existing.getUserId());
            throw new RefreshTokenReuseException();
        }
        if (existing.isExpired()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }

        existing.markRotated(Instant.now());
        repository.save(existing);
        return existing;
    }

    public void revokeToken(String rawToken) {
        String tokenHash = sha256(rawToken);
        RefreshToken token = repository.findByToken(tokenHash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
        if (token.getRevokedAt() == null) {
            token.setRevokedAt(Instant.now());
            repository.save(token);
        }
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
