-- Lets the expired-token purge find its rows without scanning the whole table.
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);
