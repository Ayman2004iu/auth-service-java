package com.authplatform.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Rejects a replayed refresh token with the usual non-revealing 401. A separate type so the refresh
 * transaction can commit the family revocation for this case only ({@code noRollbackFor}).
 */
public class RefreshTokenReuseException extends ResponseStatusException {

    public RefreshTokenReuseException() {
        super(HttpStatus.UNAUTHORIZED, "Invalid credentials");
    }
}
