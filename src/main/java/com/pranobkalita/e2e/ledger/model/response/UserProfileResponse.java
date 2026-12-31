package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserProfileResponse(
        UUID id,
        String email,
        String fullName,
        String provider,
        String role,
        Instant createdAt
) {
}
