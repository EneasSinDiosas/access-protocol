-- A null expiration date represents a permanent invitation.
ALTER TABLE invitations
    ALTER COLUMN expires_at DROP NOT NULL;