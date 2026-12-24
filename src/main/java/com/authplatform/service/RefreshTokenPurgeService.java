package com.authplatform.service;

import com.authplatform.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Deletes long-expired refresh tokens so the table does not grow forever.
 *
 * <p>A row is kept until it has been expired for one full token lifetime, revoked or not, because
 * reuse detection recognises a replay by finding its row (ADR-005).
 */
@Service
public class RefreshTokenPurgeService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenPurgeService.class);

    private final RefreshTokenRepository repository;

    private final long tokenTtlMs;

    public RefreshTokenPurgeService(RefreshTokenRepository repository,
                                    @Value("${app.refresh-token.ttl-ms:604800000}") long tokenTtlMs) {
        this.repository = repository;
        this.tokenTtlMs = tokenTtlMs;
    }

    // The first run is soon after startup, not one interval later: an instance that restarts or
    // sleeps more often than the interval would otherwise never purge.
    @Scheduled(initialDelay = 60_000,
            fixedDelayString = "${app.refresh-token.purge-interval-ms:3600000}")
    @Transactional
    public void purgeExpired() {
        int deleted = repository.deleteExpiredBefore(Instant.now().minusMillis(tokenTtlMs));
        if (deleted > 0) {
            log.info("Purged {} long-expired refresh token(s)", deleted);
        }
    }
}
