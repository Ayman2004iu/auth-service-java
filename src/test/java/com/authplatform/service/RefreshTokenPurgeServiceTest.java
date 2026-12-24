package com.authplatform.service;

import com.authplatform.model.RefreshToken;
import com.authplatform.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

// Deliberately not @Transactional: the purge has to open and commit its own transaction.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:purge",
        "app.refresh-token.ttl-ms=3600000",
        "app.refresh-token.purge-interval-ms=123456"
})
class RefreshTokenPurgeServiceTest {

    @Autowired RefreshTokenPurgeService purgeService;
    @Autowired RefreshTokenRepository repository;
    @Autowired ScheduledTaskHolder scheduledTasks;

    @Test
    void purgeExpired_deletesOnlyTokensExpiredForLongerThanOneLifetime_revokedOrNot() {
        Instant now = Instant.now();
        Duration lifetime = Duration.ofHours(1); // app.refresh-token.ttl-ms above
        Instant longExpired = now.minus(lifetime).minusSeconds(60);
        Instant expiredWithinLifetime = now.minus(lifetime).plusSeconds(60);
        Instant unexpired = now.plus(lifetime);
        Long old = save("old", longExpired, false);
        Long oldRevoked = save("old-revoked", longExpired, true);
        Long recent = save("recent", expiredWithinLifetime, false);
        Long recentRevoked = save("recent-revoked", expiredWithinLifetime, true);
        Long active = save("active", unexpired, false);
        Long revoked = save("revoked", unexpired, true);

        purgeService.purgeExpired();

        assertThat(repository.existsById(old)).isFalse();
        assertThat(repository.existsById(oldRevoked)).isFalse();
        assertThat(repository.existsById(recent)).isTrue();
        assertThat(repository.existsById(recentRevoked)).isTrue();
        assertThat(repository.existsById(active)).isTrue();
        assertThat(repository.existsById(revoked)).isTrue();
    }

    @Test
    void purgeIsScheduled_atTheConfiguredInterval() {
        assertThat(scheduledTasks.getScheduledTasks())
                .extracting(ScheduledTask::getTask)
                .filteredOn(task -> task.toString().endsWith("RefreshTokenPurgeService.purgeExpired"))
                .singleElement()
                .isInstanceOfSatisfying(FixedDelayTask.class, task ->
                        assertThat(task.getIntervalDuration()).isEqualTo(Duration.ofMillis(123456)));
    }

    private Long save(String hash, Instant expiresAt, boolean revoked) {
        RefreshToken token = new RefreshToken(hash, 1L, expiresAt);
        if (revoked) {
            token.setRevokedAt(Instant.now());
        }
        return repository.save(token).getId();
    }
}
