package com.authplatform.service;

import com.authplatform.dto.AuthResponse;
import com.authplatform.dto.LoginRequest;
import com.authplatform.dto.SignupRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Reuse detection must need only the connection its request already holds. With a second one, enough
 * parallel replays each hold one connection while waiting for another, and the whole pool stalls.
 * A pool of one makes that deterministic: any second connection times out.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:reusepool",
        "spring.datasource.hikari.maximum-pool-size=1",
        "spring.datasource.hikari.connection-timeout=1000"
})
class RefreshTokenReusePoolTest {

    @Autowired AuthService authService;

    @Test
    void reuseDetection_usesOneConnection_andCommitsFamilyRevocationDespite401() {
        SignupRequest signup = new SignupRequest();
        signup.setEmail("pool@example.com");
        signup.setPassword("pass1234");
        String stolen = authService.signup(signup).getRefreshToken();

        LoginRequest login = new LoginRequest();
        login.setEmail("pool@example.com");
        login.setPassword("pass1234");
        AuthResponse otherDevice = authService.login(login);

        authService.logout(stolen);

        assertUnauthorized(stolen);
        assertUnauthorized(otherDevice.getRefreshToken());
    }

    private void assertUnauthorized(String refreshToken) {
        assertThatThrownBy(() -> authService.refresh(refreshToken))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401");
    }
}
