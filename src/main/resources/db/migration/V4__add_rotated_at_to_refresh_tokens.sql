-- Separates "revoked because it was rotated" from "revoked by logout or theft response".
-- Only rotation opens the short reuse grace window (ADR-005). NULL for existing rows: no grace.
ALTER TABLE refresh_tokens ADD COLUMN rotated_at TIMESTAMP NULL;
