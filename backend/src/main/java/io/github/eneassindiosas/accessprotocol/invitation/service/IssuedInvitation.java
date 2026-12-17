package io.github.eneassindiosas.accessprotocol.invitation.service;

import java.time.Instant;
import java.util.UUID;

/**
 * Contains the original invitation credential returned at issuance.
 */
public record IssuedInvitation(
        UUID invitationId,
        String token,
        Instant expiresAt
) {

    @Override
    public String toString() {
        return "IssuedInvitation[invitationId=" + invitationId
                + ", token=REDACTED"
                + ", expiresAt=" + expiresAt + "]";
    }
}