package com.authplatform.service;

import com.authplatform.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Deletes expired refresh tokens so the table does not grow forever.
 *
 * <p>Only expiry matters: a revoked but unexpired token must stay, because reuse detection
 * recognises a replay by finding its row (ADR-005).
 */
@Service
public class RefreshTokenPurgeService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenPurgeService.class);

    private final RefreshTokenRepository repository;

    public RefreshTokenPurgeService(RefreshTokenRepository repository) {
        this.repository = repository;
    }

    // The first run is soon after startup, not one interval later: an instance that restarts or
    // sleeps more often than the interval would otherwise never purge.
    @Scheduled(initialDelay = 60_000,
            fixedDelayString = "${app.refresh-token.purge-interval-ms:3600000}")
    @Transactional
    public void purgeExpired() {
        int deleted = repository.deleteExpiredBefore(Instant.now());
        if (deleted > 0) {
            log.info("Purged {} expired refresh token(s)", deleted);
        }
    }
}
