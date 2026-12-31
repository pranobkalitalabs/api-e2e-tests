package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserProfileResponse(
        UUID id,
        String email,
        String username,
        String fullName,
        String dateOfBirth,
        String nationality,
        String kycStatus,
        Instant kycVerifiedAt,
        String provider,
        String role,
        Instant createdAt
) {
}
