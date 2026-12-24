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
        "app.refresh-token.purge-interval-ms=123456"
})
class RefreshTokenPurgeServiceTest {

    @Autowired RefreshTokenPurgeService purgeService;
    @Autowired RefreshTokenRepository repository;
    @Autowired ScheduledTaskHolder scheduledTasks;

    @Test
    void purgeExpired_deletesExpiredRows_andKeepsUnexpiredOnesEvenIfRevoked() {
        Instant past = Instant.now().minusSeconds(60);
        Instant future = Instant.now().plusSeconds(3600);
        Long expired = save("expired", past, false);
        Long expiredRevoked = save("expired-revoked", past, true);
        Long active = save("active", future, false);
        Long revoked = save("revoked", future, true);

        purgeService.purgeExpired();

        assertThat(repository.existsById(expired)).isFalse();
        assertThat(repository.existsById(expiredRevoked)).isFalse();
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
